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

public class LoginRedirectTest extends BaseOIDCTest {
  private static String sha256(String value) throws Exception {
    byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
  }

  @Test
  public void authorizeURL_codeChallenge_matchesSHA256OfCookieVerifier() throws Exception {
    // Use case: The login redirect's PKCE code challenge is the base64url SHA-256 digest of a verifier that is stored
    // only in the state cookie. The state sent in the URL is a different value and does not produce the challenge.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/login", null);
      Cookie cookie = getCookie(res, "oidc_state");
      assertNotNull(cookie, "Expected oidc_state cookie");

      String location = res.headers().firstValue("Location").orElseThrow();
      Map<String, String> params = parseQuery(URI.create(location).getRawQuery());
      String state = params.get("state");
      String challenge = params.get("code_challenge");
      assertNotNull(challenge);

      // The cookie is the state followed by the verifier
      assertTrue(cookie.getValue().startsWith(state + "."), "Unexpected cookie [" + cookie.getValue() + "]");
      String verifier = cookie.getValue().substring(state.length() + 1);
      assertTrue(verifier.matches("[0-9a-f]{64}"), "Unexpected verifier [" + verifier + "]");
      assertFalse(location.contains(verifier), "The verifier must not appear in the authorize URL");

      assertEquals(challenge, sha256(verifier));
      assertNotEquals(challenge, sha256(state));
    }
  }

  @DataProvider
  public Object[][] invalidAuthorizationParameters() {
    return new Object[][]{
        {"client_id"}, {"code_challenge"}, {"code_challenge_method"}, {"idp_hint"}, {"redirect_uri"},
        {"response_type"}, {"scope"}, {"state"}, {"tenant"}, {""}, {" "}
    };
  }

  @Test
  public void loginPath_addsAuthorizationParametersPerRequest() throws Exception {
    // Use case: A login can supply provider metadata and request fresh authentication without affecting later logins.
    String device = "André + Pixel & state=other #1";
    var browser = BrowserSettings.builder().authorizationParameters(req -> {
      if ("recent".equals(req.getURLParameter("verify"))) {
        return Map.of("metaData.device.name", device, "prompt", "login", "max_age", "0");
      }
      return Map.of();
    }).build();

    try (var web = new Web()) {
      web.install(OIDC.sessionEndpoints(loginConfig(), browser));
      web.start(PORT);

      // Application values travel alongside the provider query, hint and state without changing their meaning.
      var response = get("/login?verify=recent&idp_hint=provider&return_to=/account", null);
      assertEquals(response.statusCode(), 302);
      var params = parseQuery(URI.create(response.headers().firstValue("Location").orElseThrow()).getRawQuery());
      assertEquals(params.get("metaData.device.name"), device);
      assertEquals(params.get("prompt"), "login");
      assertEquals(params.get("max_age"), "0");
      assertEquals(params.get("tenant"), "one");
      assertEquals(params.get("idp_hint"), "provider");
      assertTrue(getCookie(response, "oidc_state").getValue().startsWith(params.get("state") + "."));
      assertEquals(getCookie(response, "oidc_return_to").getValue(), "/account");

      // A normal login neither inherits those values nor forwards arbitrary input.
      response = get("/login?prompt=none", null);
      assertEquals(response.statusCode(), 302);
      params = parseQuery(URI.create(response.headers().firstValue("Location").orElseThrow()).getRawQuery());
      assertFalse(params.containsKey("metaData.device.name"));
      assertFalse(params.containsKey("prompt"));
      assertFalse(params.containsKey("max_age"));
    }
  }

  @Test(dataProvider = "invalidAuthorizationParameters")
  public void loginPath_rejectsInvalidParameter(String name) throws Exception {
    // Use case: A blank or conflicting parameter fails before the login flow sets cookies or redirects.
    var browser = BrowserSettings.builder().authorizationParameters(req -> Map.of(name, "override")).build();
    var endpoints = OIDC.sessionEndpoints(loginConfig(), browser);
    var req = new HTTPRequest();
    req.setPath("/login");
    req.setHost("localhost");
    var res = new HTTPResponse();

    var e = expectThrows(IllegalArgumentException.class, () -> endpoints.handle(req, res, (request, response) -> fail()));
    String expected = name.isBlank() ? "Authorization parameter names must not be blank"
        : "Authorization parameter [" + name + "] is already managed by the login flow or the authorization endpoint";
    assertEquals(e.getMessage(), expected);
    assertNull(res.getRedirect());
    assertTrue(res.getCookies().isEmpty());
  }

  @Test
  public void loginPath_appendsIdpHintToAuthorizeURL_whenProvided() throws Exception {
    // Use case: An IdP hint passed to the login path is forwarded on the authorize URL.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/login?idp_hint=11111111-2222-3333-4444-200000000001", null);
      assertEquals(res.statusCode(), 302);

      String location = res.headers().firstValue("Location").orElseThrow();
      Map<String, String> params = parseQuery(URI.create(location).getRawQuery());
      assertEquals(params.get("idp_hint"), "11111111-2222-3333-4444-200000000001");
    }
  }

  @Test
  public void loginPath_doesNotSetReturnToCookie_forAbsoluteURL() throws Exception {
    // Use case: An absolute return-to URL is ignored and no return-to cookie is set, which prevents an open redirect.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      String evil = URLEncoder.encode("https://evil.com/", StandardCharsets.UTF_8);
      HttpResponse<String> res = get("/login?return_to=" + evil, null);
      Cookie returnTo = getCookie(res, "oidc_return_to");
      assertNull(returnTo, "Expected no oidc_return_to cookie for absolute URL");
    }
  }

  @Test
  public void loginPath_doesNotSetReturnToCookie_forCharactersBrowsersRewrite() throws Exception {
    // Use case: A return-to path holding a control character, a backslash or a semicolon is ignored and no return-to
    // cookie is set. Browsers drop tabs and newlines and turn backslashes into slashes, which makes such a path a URL
    // for another host, and a cookie value cannot hold a semicolon.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      for (String evil : List.of("/\t/evil.com/path", "/\n/evil.com/path", "/\r/evil.com/path", "/\\evil.com/path", "/a/..\\..\\evil.com", "/a;b")) {
        HttpResponse<String> res = get("/login?return_to=" + URLEncoder.encode(evil, StandardCharsets.UTF_8), null);
        assertEquals(res.statusCode(), 302);
        assertNull(getCookie(res, "oidc_return_to"), "Expected no oidc_return_to cookie for [" + URLEncoder.encode(evil, StandardCharsets.UTF_8) + "]");
      }
    }
  }

  @Test
  public void loginPath_doesNotSetReturnToCookie_forProtocolRelativeURL() throws Exception {
    // Use case: A protocol-relative return-to URL is ignored and no return-to cookie is set, which prevents an open
    // redirect.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      String evil = URLEncoder.encode("//evil.com/path", StandardCharsets.UTF_8);
      HttpResponse<String> res = get("/login?return_to=" + evil, null);
      Cookie returnTo = getCookie(res, "oidc_return_to");
      assertNull(returnTo, "Expected no oidc_return_to cookie for protocol-relative URL");
    }
  }

  @Test
  public void loginPath_redirectsToAuthorizeURL_withRequiredParams() throws Exception {
    // Use case: The login path redirects to the IdP's authorize endpoint with every required authorization code and
    // PKCE parameter.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/login", null);
      assertEquals(res.statusCode(), 302);

      String location = res.headers().firstValue("Location").orElseThrow();
      URI uri = URI.create(location);
      String base = uri.getScheme() + "://" + uri.getAuthority() + uri.getPath();
      assertEquals(base, FA_BASE_URL + "/oauth2/authorize/" + STANDARD_TENANT_ID);

      Map<String, String> params = parseQuery(uri.getRawQuery());
      assertEquals(params.get("response_type"), "code");
      assertEquals(params.get("client_id"), STANDARD_APP_ID);
      assertEquals(params.get("redirect_uri"), BASE_URL + "/oidc/return");
      assertEquals(params.get("scope"), "openid profile email offline_access");
      assertEquals(params.get("code_challenge_method"), "S256");
      assertNotNull(params.get("state"));
      assertNotNull(params.get("code_challenge"));
    }
  }

  @Test
  public void loginPath_setsReturnToCookie_forSafeRelativePath() throws Exception {
    // Use case: A relative return-to path is saved in the return-to cookie.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      String safe = URLEncoder.encode("/app/groups/foo/verify", StandardCharsets.UTF_8);
      HttpResponse<String> res = get("/login?return_to=" + safe, null);
      Cookie returnTo = getCookie(res, "oidc_return_to");
      assertNotNull(returnTo, "Expected oidc_return_to cookie");
      assertEquals(returnTo.getValue(), "/app/groups/foo/verify");
    }
  }

  @Test
  public void loginPath_setsStateCookie_withHexValuesAndTransientAttributes() throws Exception {
    // Use case: The login path sets a state cookie of two random hex values that's HttpOnly, SameSite=Lax and lasts only for the
    // browser session.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/login", null);
      Cookie state = getCookie(res, "oidc_state");
      assertNotNull(state, "Expected oidc_state cookie");

      String value = state.getValue();
      assertTrue(value.matches("[0-9a-f]{32}\\.[0-9a-f]{64}"), "Unexpected state cookie value [" + value + "]");

      assertTrue(state.isHttpOnly(), "Expected HttpOnly");
      assertEquals(state.getSameSite(), Cookie.SameSite.Lax);
      assertNull(state.getMaxAge(), "state cookie should be transient");
    }
  }

  @Test
  public void unauthenticatedRequest_redirectsToLoginPath_withoutReturnToCookie_forSemicolon() throws Exception {
    // Use case: An unauthenticated request whose path or query string has a semicolon, which a cookie value cannot
    // hold, still redirects to the login path, with no return-to cookie.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(ssr.authenticated());
        p.get("/{id}", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      for (String path : List.of("/protected/a;b", "/protected/a?sort=name;desc")) {
        HttpResponse<String> res = get(path, null);
        assertEquals(res.statusCode(), 302, "Unexpected status for [" + path + "]");
        assertEquals(res.headers().firstValue("Location").orElse(null), "/login");
        assertNull(getCookie(res, "oidc_return_to"), "Expected no oidc_return_to cookie for [" + path + "]");
      }
    }
  }

  @Test
  public void unauthenticatedRequest_redirectsToLoginPath_withReturnToCookie() throws Exception {
    // Use case: An unauthenticated request to a protected page redirects to the login path and saves the original path
    // and query string in a transient, HttpOnly, SameSite=Lax cookie.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(ssr.authenticated());
        p.get("/foo", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/protected/foo?tab=billing&page=2", null);
      assertEquals(res.statusCode(), 302);
      assertEquals(res.headers().firstValue("Location").orElse(null), "/login");

      Cookie returnTo = getCookie(res, "oidc_return_to");
      assertNotNull(returnTo, "Expected oidc_return_to cookie");
      assertEquals(returnTo.getValue(), "/protected/foo?tab=billing&page=2");
      assertTrue(returnTo.isHttpOnly(), "Expected HttpOnly");
      assertEquals(returnTo.getSameSite(), Cookie.SameSite.Lax);
      assertNull(returnTo.getMaxAge(), "return-to cookie should be transient");
    }
  }

  private static OIDCConfig loginConfig() {
    return OIDCConfig.builder().issuer(STANDARD_ISSUER)
                     .authorizeEndpoint(URI.create(FA_BASE_URL + "/oauth2/authorize?%74enant=one"))
                     .clientId(STANDARD_APP_ID).clientSecret(STANDARD_APP_SECRET).build();
  }
}
