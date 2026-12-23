/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc.internal;

import module java.base;
import module org.lattejava.http;
import module org.lattejava.web;

/**
 * Handles the logout path. If the IdP has a logout endpoint, this redirects to it (using a meta refresh for POST
 * requests so a strict CSP does not block the redirect). Otherwise, it clears the tokens and session cookies and
 * redirects to the post-logout page.
 *
 * @author Brian Pontarelli
 */
public class LogoutHandler implements Handler {
  private static final System.Logger LOG = System.getLogger(LogoutHandler.class.getName());

  private final BrowserSettings browser;
  private final OIDCConfig config;

  public LogoutHandler(OIDCConfig config, BrowserSettings browser) {
    this.config = config;
    this.browser = browser;
  }

  @Override
  public void handle(HTTPRequest req, HTTPResponse res) throws Exception {
    URI logoutEndpoint = config.logoutEndpoint();
    String idToken = null;
    if (logoutEndpoint != null || browser.refreshTokenRevoker() != null) {
      Tokens tokens = browser.tokenReader().read(req);
      idToken = tokens.idToken();
      if (browser.refreshTokenRevoker() != null && tokens.refreshToken() != null && !tokens.refreshToken().isBlank()) {
        try {
          browser.refreshTokenRevoker().revoke(tokens);
        } catch (Exception e) {
          // Provider exceptions can contain tokens or client credentials.
          LOG.log(System.Logger.Level.WARNING, "Refresh token revocation failed during logout");
          if (e instanceof InterruptedException) {
            Thread.currentThread().interrupt();
          }
        }
      }
    }

    if (logoutEndpoint == null) {
      browser.tokenWriter().clear(req, res);
      Tools.clearCookie(req, res, browser.stateCookieName());
      Tools.clearCookie(req, res, browser.returnToCookieName());
      res.sendRedirect(browser.postLogoutPage());
      return;
    }

    URI returnURI = URI.create(req.getBaseURL() + browser.logoutReturnPath());

    StringBuilder url = new StringBuilder(logoutEndpoint.toString());
    url.append(url.indexOf("?") < 0 ? '?' : '&')
       .append("post_logout_redirect_uri=")
       .append(URLEncoder.encode(returnURI.toString(), StandardCharsets.UTF_8))
       .append("&client_id=")
       .append(URLEncoder.encode(config.clientId(), StandardCharsets.UTF_8));
    if (idToken != null) {
      url.append("&id_token_hint=")
         .append(URLEncoder.encode(idToken, StandardCharsets.UTF_8));
    }

    if (req.getMethod().is(HTTPMethod.POST)) {
      // POSTs might not work if the CSP is strict. This uses a meta-refresh to break a CSP redirect after a form post
      Tools.writeMetaRefresh(res, url.toString());
    } else {
      res.sendRedirect(url.toString());
    }
  }
}
