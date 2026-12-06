/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module java.net.http;
import module org.lattejava.http;
import module org.lattejava.web;
import module org.testng;

import static org.lattejava.web.tests.oidc.FusionAuthFixture.*;
import static org.testng.Assert.*;

public class CallbackTest extends BaseOIDCTest {
  private static final int MOCK_PORT = 9099;

  private static void assertAuthCookies(HttpResponse<String> res) {
    Cookie access = getCookie(res, "access_token");
    assertNotNull(access, "Expected access_token cookie");
    assertTrue(access.isHttpOnly(), "access_token should be HttpOnly");
    assertExpiresIn(access.getMaxAge());

    Cookie id = getCookie(res, "id_token");
    assertNotNull(id, "Expected id_token cookie");
    assertFalse(id.isHttpOnly(), "id_token should not be HttpOnly (SPA reads claims)");
    assertExpiresIn(id.getMaxAge());

    Cookie refresh = getCookie(res, "refresh_token");
    assertNotNull(refresh, "Expected refresh_token cookie");
    assertTrue(refresh.isHttpOnly(), "refresh_token should be HttpOnly");
    assertEquals(refresh.getMaxAge(), Long.valueOf(Duration.ofDays(30).toSeconds()));
  }

  private static void assertExpiresIn(Long actual) {
    assertNotNull(actual);
    assertTrue(actual >= 3600L - 5 && actual <= 3600L,
        "Expected Max-Age within 5s of [" + 3600L + "], got [" + actual + "]");
  }

  private static void assertOIDCErrorRedirect(HttpResponse<String> res, String expectedCode, String expectedDescription) {
    assertEquals(res.statusCode(), 302);
    String location = res.headers().firstValue("Location").orElseThrow();
    assertTrue(location.startsWith("/?oidc_error="), "Expected /?oidc_error=... got [" + location + "]");
    Map<String, String> params = parseQuery(URI.create(location).getRawQuery());
    assertEquals(params.get("oidc_error"), expectedCode);
    assertEquals(params.get("oidc_error_description"), expectedDescription);
  }

  @Test
  public void blankCode_redirectsToLandingWithOIDCError() throws Exception {
    // Use case: The IdP calls back with a matching state but an empty code parameter. The callback redirects 302 to the
    // landing page with oidc_error=missing_code and its description.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/oidc/return?state=abc&code=", "oidc_state=abc");
      assertOIDCErrorRedirect(res, "missing_code", "Missing authorization code");
    }
  }

  @Test
  public void errorQueryParam_clearsCookies_redirectsToLanding_withOIDCErrorParam() throws Exception {
    // Use case: The IdP calls back with error=access_denied because the user cancelled the login. The callback
    // redirects 302 to the landing page with the error code and description passed through, and clears the
    // access_token, id_token, refresh_token, oidc_state and oidc_return_to cookies with Max-Age=0.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/oidc/return?error=access_denied&error_description=user+cancelled",
          "oidc_state=abc; oidc_return_to=" + BASE_URL + "/somewhere");
      assertOIDCErrorRedirect(res, "access_denied", "user cancelled");

      for (String name : List.of("access_token", "id_token", "refresh_token", "oidc_state", "oidc_return_to")) {
        Cookie c = getCookie(res, name);
        assertNotNull(c, "Expected clear-cookie for [" + name + "]");
        assertEquals(c.getMaxAge(), Long.valueOf(0L), "Expected Max-Age=0 for [" + name + "]");
      }
    }
  }

  @Test
  public void missingCodeQueryParam_redirectsToLandingWithOIDCError() throws Exception {
    // Use case: The IdP calls back with a matching state but no code parameter at all. The callback redirects 302 to
    // the landing page with oidc_error=missing_code and its description.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/oidc/return?state=abc", "oidc_state=abc");
      assertOIDCErrorRedirect(res, "missing_code", "Missing authorization code");
    }
  }

  @Test
  public void missingStateCookie_redirectsToLandingWithOIDCError() throws Exception {
    // Use case: The callback receives a state and a code but the browser sends no oidc_state cookie to compare against.
    // The callback redirects 302 to the landing page with oidc_error=invalid_state.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/oidc/return?state=abc&code=xyz", null);
      assertOIDCErrorRedirect(res, "invalid_state", "Invalid state");
    }
  }

  @Test
  public void stateCookieMismatch_redirectsToLandingWithOIDCError() throws Exception {
    // Use case: The state query parameter differs from the value in the oidc_state cookie, as in a forged callback. The
    // callback redirects 302 to the landing page with oidc_error=invalid_state.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/oidc/return?state=abc&code=xyz", "oidc_state=different");
      assertOIDCErrorRedirect(res, "invalid_state", "Invalid state");
    }
  }

  @Test
  public void successfulCodeExchange_redirectsToReturnToCookie_whenSet() throws Exception {
    // Use case: A real FusionAuth authorization code arrives with a matching state and an oidc_return_to cookie
    // pointing at /dashboard. The code is exchanged, the access, id and refresh token cookies are set, and the 302 goes
    // to the saved /dashboard URL.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      var auth = FIXTURE.fetchAuthorizationCode(USER_EMAIL, DEFAULT_PASSWORD, BASE_URL + "/oidc/return");

      HttpResponse<String> res = get("/oidc/return?code=" + auth.code() + "&state=" + auth.state(),
          "oidc_state=" + auth.state() + "; oidc_return_to=" + BASE_URL + "/dashboard");
      assertEquals(res.statusCode(), 302);
      assertEquals(res.headers().firstValue("Location").orElse(null), BASE_URL + "/dashboard");

      assertAuthCookies(res);
    }
  }

  @Test
  public void successfulCodeExchange_setsAuthCookies_andRedirectsToPostLoginLanding() throws Exception {
    // Use case: A real FusionAuth authorization code arrives with a matching state and no oidc_return_to cookie. The
    // code is exchanged, the response sets an HttpOnly access_token, a readable id_token and an HttpOnly 30 day
    // refresh_token cookie, and the 302 goes to the default landing page [/].
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      var auth = FIXTURE.fetchAuthorizationCode(USER_EMAIL, DEFAULT_PASSWORD, BASE_URL + "/oidc/return");

      HttpResponse<String> res = get("/oidc/return?code=" + auth.code() + "&state=" + auth.state(),
          "oidc_state=" + auth.state());
      assertEquals(res.statusCode(), 302);
      assertEquals(res.headers().firstValue("Location").orElse(null), "/");

      assertAuthCookies(res);
    }
  }

  @Test
  public void tokenEndpointReturnsBadIDToken_redirectsWithInvalidIDTokenError() throws Exception {
    // Use case: The token endpoint answers 200 but the id_token in the response is not a decodable JWT. The callback
    // redirects 302 to the landing page with oidc_error=invalid_id_token.
    try (MockIdP mock = new MockIdP(MOCK_PORT)) {
      var mockConfig = OIDCConfig.builder()
                                 .issuer(mock.issuer())
                                 .clientId("c")
                                 .clientSecret("s")
                                 .build();
      Middleware mockSessionEndpoints = OIDC.sessionEndpoints(mockConfig);
      mock.onTokenEndpoint(200, "{\"access_token\":\"opaque\",\"id_token\":\"not.a.jwt\",\"expires_in\":3600}");

      try (var web = new Web()) {
        web.install(mockSessionEndpoints);
        web.start(PORT);

        HttpResponse<String> res = get("/oidc/return?code=code&state=abc", "oidc_state=abc");
        assertOIDCErrorRedirect(res, "invalid_id_token", "Invalid ID token");
      }
    }
  }

  @Test
  public void tokenEndpointReturnsMissingTokens_redirectsWithTokenExchangeFailedError() throws Exception {
    // Use case: The token endpoint answers 200 with a body that has no access_token or id_token. The callback redirects
    // 302 to the landing page with oidc_error=token_exchange_failed.
    try (MockIdP mock = new MockIdP(MOCK_PORT)) {
      var mockConfig = OIDCConfig.builder()
                                 .issuer(mock.issuer())
                                 .clientId("c")
                                 .clientSecret("s")
                                 .build();
      Middleware mockSessionEndpoints = OIDC.sessionEndpoints(mockConfig);
      mock.onTokenEndpoint(200, "{\"expires_in\":3600}");

      try (var web = new Web()) {
        web.install(mockSessionEndpoints);
        web.start(PORT);

        HttpResponse<String> res = get("/oidc/return?code=code&state=abc", "oidc_state=abc");
        assertOIDCErrorRedirect(res, "token_exchange_failed", "Token exchange failed");
      }
    }
  }

  @Test
  public void tokenEndpointReturnsNon2xx_redirectsWithTokenExchangeFailedError() throws Exception {
    // Use case: The token endpoint rejects the code exchange with 400 invalid_request. The callback redirects 302 to
    // the landing page with oidc_error=token_exchange_failed.
    try (MockIdP mock = new MockIdP(MOCK_PORT)) {
      var mockConfig = OIDCConfig.builder()
                                 .issuer(mock.issuer())
                                 .clientId("c")
                                 .clientSecret("s")
                                 .build();
      Middleware mockSessionEndpoints = OIDC.sessionEndpoints(mockConfig);
      mock.onTokenEndpoint(400, "{\"error\":\"invalid_request\"}");

      try (var web = new Web()) {
        web.install(mockSessionEndpoints);
        web.start(PORT);

        HttpResponse<String> res = get("/oidc/return?code=code&state=abc", "oidc_state=abc");
        assertOIDCErrorRedirect(res, "token_exchange_failed", "Token exchange failed");
      }
    }
  }
}
