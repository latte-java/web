/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module java.logging;
import module java.net.http;
import module org.lattejava.http;
import module org.lattejava.web;
import module org.testng;

import static org.lattejava.web.tests.oidc.FusionAuthFixture.*;
import static org.testng.Assert.*;

public class LogoutTest extends BaseOIDCTest {
  @DataProvider
  public Object[][] logoutCases() {
    return new Object[][]{
        {false, null, false},
        {false, " ", false},
        {false, "refresh", false},
        {false, "refresh", true},
        {true, "refresh", false},
        {true, "refresh", true}
    };
  }

  @Test
  public void logoutPath_interruptedRevocation() throws Exception {
    // Use case: An interrupted revocation preserves interruption and logs a warning without provider secrets.
    var browser = BrowserSettings.builder().tokenReader(req -> new Tokens(null, "sensitive", null, null))
                                 .refreshTokenRevoker(token -> {
                                   throw new InterruptedException("Provider rejected " + token);
                                 }).build();
    var endpoints = OIDC.sessionEndpoints(configBuilder().build(), browser);
    var req = new HTTPRequest();
    req.setMethod(HTTPMethod.GET);
    req.setPath("/logout");
    var res = new HTTPResponse();

    // Invoke the middleware on this thread so we can observe and clear its interrupt flag.
    var logger = java.util.logging.Logger.getLogger("org.lattejava.web.oidc.internal.LogoutHandler");
    var output = new ByteArrayOutputStream();
    var handler = new StreamHandler(output, new SimpleFormatter());
    logger.addHandler(handler);
    try {
      endpoints.handle(req, res, (request, response) -> fail("Logout fell through"));
      assertTrue(Thread.currentThread().isInterrupted());
    } finally {
      Thread.interrupted();
      logger.removeHandler(handler);
      handler.close();
    }

    assertEquals(res.getStatus(), 302);
    assertTrue(output.toString().contains("Refresh token revocation failed during logout"));
    assertFalse(output.toString().contains("sensitive"));
  }

  @Test
  public void logoutPath_readerFails() throws Exception {
    // Use case: A broken token store cannot prevent local cookie clearing when revocation is enabled.
    var browser = BrowserSettings.builder().tokenReader(req -> {
      throw new IllegalStateException("Token store unavailable");
    }).refreshTokenRevoker(token -> fail("Unexpected revocation")).build();

    try (var web = new Web()) {
      web.install(OIDC.sessionEndpoints(configBuilder().build(), browser));
      web.start(PORT);
      var response = get("/logout", null);
      assertEquals(response.statusCode(), 302);
      assertEquals(response.headers().firstValue("Location").orElseThrow(), "/");
      assertEquals(getCookie(response, "refresh_token").getMaxAge(), Long.valueOf(0L));
    }
  }

  @Test(dataProvider = "unsupportedMethods")
  public void logoutPath_unsupportedMethod(String method) throws Exception {
    // Use case: Unsupported methods leave the session untouched and advertise the supported logout methods.
    var reads = new AtomicInteger();
    var browser = BrowserSettings.builder().tokenReader(req -> {
      reads.incrementAndGet();
      return new Tokens(null, "refresh", null, null);
    }).refreshTokenRevoker(token -> fail("Unexpected revocation")).build();

    try (var web = new Web()) {
      web.install(OIDC.sessionEndpoints(configBuilder().build(), browser));
      web.start(PORT);
      var response = send(method, "/logout");
      assertEquals(response.statusCode(), 405);
      assertEquals(response.headers().firstValue("Allow").orElseThrow(), "GET, POST");
      assertTrue(response.headers().allValues("Set-Cookie").isEmpty());
      assertEquals(reads.get(), 0);
    }
  }

  @Test
  public void logoutPath_withLogoutEndpoint_butNoIdTokenCookie_omitsIdTokenHint() throws Exception {
    // Use case: Logging out without an ID token cookie redirects to the IdP's logout endpoint without an ID token hint.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/logout", null);
      assertEquals(res.statusCode(), 302);

      URI uri = URI.create(res.headers().firstValue("Location").orElseThrow());
      Map<String, String> params = parseQuery(uri.getRawQuery());
      assertEquals(params.get("post_logout_redirect_uri"), BASE_URL + "/oidc/logout-return");
      assertEquals(params.get("client_id"), STANDARD_APP_ID);
      assertNull(params.get("id_token_hint"), "Expected no id_token_hint when cookie absent");
    }
  }

  @Test
  public void logoutPath_withLogoutEndpoint_post_writesMetaRefreshToIdP() throws Exception {
    // Use case: Logging out with a form POST answers with a meta-refresh page to the IdP's logout endpoint instead of a
    // redirect, so a strict CSP form-action does not block it.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      try (HttpClient client = HttpClient.newBuilder()
                                         .followRedirects(HttpClient.Redirect.NEVER)
                                         .build()) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE_URL + "/logout"))
                                     .header("Cookie", "id_token=opaque-id-token")
                                     .POST(HttpRequest.BodyPublishers.noBody())
                                     .build();
        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(res.statusCode(), 200);
        assertEquals(res.headers().firstValue("Content-Type").orElse(null), "text/html; charset=utf-8");

        Matcher m = Pattern.compile("<meta http-equiv=\"refresh\" content=\"0; url=([^\"]+)\">").matcher(res.body());
        assertTrue(m.find(), "Expected a meta-refresh tag in: " + res.body());

        URI uri = URI.create(m.group(1));
        String base = uri.getScheme() + "://" + uri.getAuthority() + uri.getPath();
        assertEquals(base, FA_BASE_URL + "/oauth2/logout/" + STANDARD_TENANT_ID);

        Map<String, String> params = parseQuery(uri.getRawQuery());
        assertEquals(params.get("post_logout_redirect_uri"), BASE_URL + "/oidc/logout-return");
        assertEquals(params.get("client_id"), STANDARD_APP_ID);
        assertEquals(params.get("id_token_hint"), "opaque-id-token");
      }
    }
  }

  @Test
  public void logoutPath_withLogoutEndpoint_redirectsToIdP_withAllParams() throws Exception {
    // Use case: Logging out with an ID token cookie redirects to the IdP's logout endpoint with the post-logout
    // redirect, client id and ID token hint.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/logout", "id_token=opaque-id-token");
      assertEquals(res.statusCode(), 302);

      String location = res.headers().firstValue("Location").orElseThrow();
      URI uri = URI.create(location);
      String base = uri.getScheme() + "://" + uri.getAuthority() + uri.getPath();
      assertEquals(base, FA_BASE_URL + "/oauth2/logout/" + STANDARD_TENANT_ID);

      Map<String, String> params = parseQuery(uri.getRawQuery());
      assertEquals(params.get("post_logout_redirect_uri"), BASE_URL + "/oidc/logout-return");
      assertEquals(params.get("client_id"), STANDARD_APP_ID);
      assertEquals(params.get("id_token_hint"), "opaque-id-token");
    }
  }

  @Test
  public void logoutPath_withoutLogoutEndpoint_clearedCookies_omitSecureFlag_overHttp() throws Exception {
    // Use case: When there's no IdP logout endpoint, logging out over plain HTTP clears the cookies without the Secure
    // flag so browsers honor the clear.
    try (var web = new Web()) {
      web.install(OIDC.sessionEndpoints(configBuilder().build()));
      web.start(PORT);

      // Safari drops a clear that carries Secure over plain HTTP, which would leave the user logged in.
      HttpResponse<String> res = get("/logout", "access_token=a; id_token=i; refresh_token=r");
      for (String name : List.of("access_token", "id_token", "refresh_token", "oidc_state", "oidc_return_to")) {
        Cookie c = getCookie(res, name);
        assertNotNull(c, "Expected cleared [" + name + "] cookie");
        assertFalse(c.isSecure(), "Cleared [" + name + "] cookie must NOT have Secure on plain HTTP; Safari drops Set-Cookie with Secure over http and the cookie persists.");
      }
    }
  }

  @Test
  public void logoutPath_withoutLogoutEndpoint_clearsCookies_andRedirectsToPostLogoutPage() throws Exception {
    // Use case: When there's no IdP logout endpoint, logging out finishes locally by clearing every OIDC cookie and
    // redirecting to the post-logout page.
    try (var web = new Web()) {
      web.install(OIDC.sessionEndpoints(configBuilder().build()));
      web.start(PORT);

      HttpResponse<String> res = get("/logout", "access_token=a; id_token=i; refresh_token=r");
      assertEquals(res.statusCode(), 302);
      assertEquals(res.headers().firstValue("Location").orElse(null), "/");

      for (String name : List.of("access_token", "id_token", "refresh_token", "oidc_state", "oidc_return_to")) {
        Cookie c = getCookie(res, name);
        assertNotNull(c, "Expected cleared [" + name + "] cookie");
        assertEquals(c.getMaxAge(), Long.valueOf(0L));
      }
    }
  }

  @Test
  public void logoutReturnPath_clearedCookies_omitSecureFlag_overHttp() throws Exception {
    // Use case: The logout return path over plain HTTP clears every OIDC cookie without the Secure flag so browsers
    // honor the clear.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/oidc/logout-return", "access_token=a; id_token=i; refresh_token=r; oidc_state=s; oidc_return_to=here");
      for (String name : List.of("access_token", "id_token", "refresh_token", "oidc_state", "oidc_return_to")) {
        Cookie c = getCookie(res, name);
        assertNotNull(c, "Expected cleared [" + name + "] cookie");
        assertFalse(c.isSecure(), "Cleared [" + name + "] cookie must NOT have Secure on plain HTTP; Safari drops Set-Cookie with Secure over http and the cookie persists.");
      }
    }
  }

  @Test
  public void logoutReturnPath_clearedCookies_setSecureFlag_whenForwardedHttps() throws Exception {
    // Use case: Behind a proxy that forwards HTTPS, the logout return path clears every OIDC cookie with the Secure
    // flag to match the originals.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      try (HttpClient client = HttpClient.newBuilder()
                                         .followRedirects(HttpClient.Redirect.NEVER)
                                         .build()) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(BASE_URL + "/oidc/logout-return"))
                                     .header("X-Forwarded-Proto", "https")
                                     .header("Cookie", "access_token=a; id_token=i; refresh_token=r; oidc_state=s; oidc_return_to=here")
                                     .GET()
                                     .build();
        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());

        for (String name : List.of("access_token", "id_token", "refresh_token", "oidc_state", "oidc_return_to")) {
          Cookie c = getCookie(res, name);
          assertNotNull(c, "Expected cleared [" + name + "] cookie");
          assertTrue(c.isSecure(), "Cleared [" + name + "] cookie SHOULD have Secure when X-Forwarded-Proto indicates https; otherwise it won't match the original cookie set with Secure and the clear may be ignored by strict browsers.");
        }
      }
    }
  }

  @Test
  public void logoutReturnPath_clearsAllCookies_andRedirectsToPostLogoutPage() throws Exception {
    // Use case: The logout return path clears every OIDC cookie and redirects to the post-logout page.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/oidc/logout-return", "access_token=a; id_token=i; refresh_token=r; oidc_state=s; oidc_return_to=here");
      assertEquals(res.statusCode(), 302);
      assertEquals(res.headers().firstValue("Location").orElse(null), "/");

      for (String name : List.of("access_token", "id_token", "refresh_token", "oidc_state", "oidc_return_to")) {
        Cookie c = getCookie(res, name);
        assertNotNull(c, "Expected cleared [" + name + "] cookie");
        assertEquals(c.getMaxAge(), Long.valueOf(0L));
      }
    }
  }

  @Test
  public void logoutReturnPath_hitDirectlyWithoutCookies_succeeds() throws Exception {
    // Use case: Hitting the logout return path directly with no cookies still redirects to the post-logout page.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.start(PORT);

      HttpResponse<String> res = get("/oidc/logout-return", null);
      assertEquals(res.statusCode(), 302);
      assertEquals(res.headers().firstValue("Location").orElse(null), "/");
    }
  }

  @Test(dataProvider = "logoutCases")
  public void logoutRevocation(boolean redirect, String refresh, boolean fail) throws Exception {
    // Use case: Logout attempts revocation once when a refresh token exists and completes even if the provider fails.
    var config = configBuilder().logoutEndpoint(redirect ? URI.create(FA_BASE_URL + "/logout") : null).build();
    var tokens = new Tokens(redirect ? "access" : null, refresh, "hint", null);
    var reads = new AtomicInteger();
    var attempts = new CopyOnWriteArrayList<String>();
    var browser = BrowserSettings.builder().tokenReader(req -> {
      reads.incrementAndGet();
      return tokens;
    }).refreshTokenRevoker(current -> {
      attempts.add(current);
      if (fail) {
        throw new IOException("Provider unavailable");
      }
    }).build();

    try (var web = new Web()) {
      web.install(OIDC.sessionEndpoints(config, browser));
      web.start(PORT);

      // Follow the provider round trip and verify the original ID token is still available for the hint.
      var response = get("/logout", null);
      assertEquals(response.statusCode(), 302);
      if (redirect) {
        URI location = URI.create(response.headers().firstValue("Location").orElseThrow());
        assertEquals(parseQuery(location.getRawQuery()).get("id_token_hint"), "hint");
        response = get("/oidc/logout-return", null);
      }

      // Neither the logout return nor construction of the hint should read the transport a second time.
      assertEquals(response.headers().firstValue("Location").orElseThrow(), "/");
      assertEquals(getCookie(response, "refresh_token").getMaxAge(), Long.valueOf(0L));
      assertEquals(reads.get(), 1);
      assertEquals(attempts, refresh == null || refresh.isBlank() ? List.of() : List.of(refresh));
    }
  }

  @DataProvider
  public Object[][] unsupportedMethods() {
    return new Object[][]{{"HEAD"}, {"OPTIONS"}, {"PUT"}, {"DELETE"}, {"PATCH"}};
  }

  private static OIDCConfig.Builder configBuilder() {
    return OIDCConfig.builder()
                     .authorizeEndpoint(URI.create(FA_BASE_URL + "/oauth2/authorize"))
                     .tokenEndpoint(URI.create(FA_BASE_URL + "/oauth2/token"))
                     .userinfoEndpoint(URI.create(FA_BASE_URL + "/oauth2/userinfo"))
                     .jwksEndpoint(URI.create(FA_BASE_URL + "/.well-known/jwks.json"))
                     .clientId(STANDARD_APP_ID)
                     .clientSecret(STANDARD_APP_SECRET);
  }
}
