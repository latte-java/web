/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc.internal;

import module java.base;
import module org.lattejava.http;
import module org.lattejava.web;

/**
 * Redirects the browser to the IdP's authorization endpoint with PKCE. The random state and a separate random PKCE code
 * verifier are stored together in a transient cookie as {@code state.verifier}. Only the state is sent in the URL. Any
 * safe {@code return_to} path is stored in a second transient cookie.
 *
 * @author Brian Pontarelli
 */
public class LoginHandler implements Handler {
  private static final SecureRandom RANDOM = new SecureRandom();

  private final BrowserSettings browser;
  private final OIDCConfig config;
  private final Set<String> reservedParameters;

  public LoginHandler(OIDCConfig config, BrowserSettings browser) {
    this.config = config;

    var names = new HashSet<>(List.of("client_id", "code_challenge", "code_challenge_method", "idp_hint",
        "redirect_uri", "response_type", "scope", "state"));
    String query = config.authorizeEndpoint().getRawQuery();
    if (query != null) {
      for (String parameter : query.split("&")) {
        names.add(URLDecoder.decode(parameter.split("=", 2)[0], StandardCharsets.UTF_8));
      }
    }
    this.reservedParameters = Set.copyOf(names);
    this.browser = browser;
  }

  @Override
  public void handle(HTTPRequest req, HTTPResponse res) throws Exception {
    String extra = authorizationParameters(req);

    // The state travels in URLs. The PKCE verifier must not, so it is a separate value kept only in the cookie.
    String state = randomHex(16);
    String codeVerifier = randomHex(32); // 64 hex chars; PKCE requires 43 to 128
    String codeChallenge = Tools.computeCodeChallenge(codeVerifier);

    Tools.addTransientCookie(req, res, browser.stateCookieName(), state + "." + codeVerifier);

    String returnTo = req.getURLParameter("return_to");
    if (Tools.isSafeReturnTo(returnTo)) {
      Tools.addTransientCookie(req, res, browser.returnToCookieName(), returnTo);
    }

    URI redirectURI = URI.create(req.getBaseURL() + browser.callbackPath());
    StringBuilder url = new StringBuilder(config.authorizeEndpoint().toString());
    url.append(url.indexOf("?") < 0 ? '?' : '&');
    url.append("response_type=code");
    url.append("&client_id=").append(URLEncoder.encode(config.clientId(), StandardCharsets.UTF_8));
    url.append("&redirect_uri=").append(URLEncoder.encode(redirectURI.toString(), StandardCharsets.UTF_8));
    url.append("&scope=").append(URLEncoder.encode(String.join(" ", config.scopes()), StandardCharsets.UTF_8));
    url.append("&state=").append(state);
    url.append("&code_challenge=").append(codeChallenge);
    url.append("&code_challenge_method=S256");

    String idpHint = req.getURLParameter("idp_hint");
    if (idpHint != null && !idpHint.isBlank()) {
      url.append("&idp_hint=").append(URLEncoder.encode(idpHint, StandardCharsets.UTF_8));
    }

    if (!extra.isEmpty()) {
      url.append('&').append(extra);
    }

    res.sendRedirect(url.toString());
  }

  private static String randomHex(int bytes) {
    byte[] buffer = new byte[bytes];
    RANDOM.nextBytes(buffer);
    return HexFormat.of().formatHex(buffer);
  }

  private String authorizationParameters(HTTPRequest req) {
    var parameters = browser.authorizationParameters().apply(req);
    for (String name : parameters.keySet()) {
      if (name.isBlank()) {
        throw new IllegalArgumentException("Authorization parameter names must not be blank");
      }
      if (reservedParameters.contains(name)) {
        throw new IllegalArgumentException("Authorization parameter [" + name + "] is already managed by the login flow or the authorization endpoint");
      }
    }
    return Tools.formEncode(parameters);
  }
}
