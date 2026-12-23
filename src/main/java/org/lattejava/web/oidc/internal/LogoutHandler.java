/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc.internal;

import module java.base;
import module org.lattejava.http;
import module org.lattejava.web;

/**
 * Attempts refresh token revocation on GET or POST when configured. With an IdP logout endpoint, redirects to it
 * using a meta refresh for POST so a strict CSP does not block the redirect. Otherwise, clears the tokens and
 * session cookies and redirects to the post-logout page.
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
    if (!req.getMethod().is(HTTPMethod.GET) && !req.getMethod().is(HTTPMethod.POST)) {
      res.setStatus(405);
      res.setHeader("Allow", "GET, POST");
      return;
    }

    URI logoutEndpoint = config.logoutEndpoint();
    Tokens tokens = readTokens(req);
    if (tokens != null) {
      revoke(tokens.refreshToken());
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
    if (tokens != null && tokens.idToken() != null) {
      url.append("&id_token_hint=")
         .append(URLEncoder.encode(tokens.idToken(), StandardCharsets.UTF_8));
    }

    if (req.getMethod().is(HTTPMethod.POST)) {
      // POSTs might not work if the CSP is strict. This uses a meta-refresh to break a CSP redirect after a form post
      Tools.writeMetaRefresh(res, url.toString());
    } else {
      res.sendRedirect(url.toString());
    }
  }

  private Tokens readTokens(HTTPRequest req) {
    if (config.logoutEndpoint() == null && browser.refreshTokenRevoker() == null) {
      return null;
    }

    try {
      return browser.tokenReader().read(req);
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "Unable to read tokens during logout");
      return null;
    }
  }

  private void revoke(String refreshToken) {
    var revoker = browser.refreshTokenRevoker();
    if (revoker == null || refreshToken == null || refreshToken.isBlank()) {
      return;
    }

    try {
      revoker.revoke(refreshToken);
    } catch (Exception e) {
      // Provider exceptions can contain tokens or client credentials.
      LOG.log(System.Logger.Level.WARNING, "Refresh token revocation failed during logout");
      if (e instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
    }
  }
}
