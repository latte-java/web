/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module java.net.http;
import module org.lattejava.http;
import module org.lattejava.jwt;
import module org.lattejava.web;
import module org.testng;

import static org.lattejava.web.tests.oidc.FusionAuthFixture.*;
import static org.testng.Assert.*;

public class RefreshTest extends BaseOIDCTest {
  private static final int MOCK_PORT = 9099;

  private static FusionAuthFixture fastFixture;
  private static OIDC<JWT> fastOIDC;
  private static Middleware fastSessionEndpoints;
  private static FusionAuthFixture rotatingFixture;
  private static OIDC<JWT> rotatingOIDC;
  private static Middleware rotatingSessionEndpoints;

  @BeforeClass
  public static void setupOIDC() {
    var fastConfig = OIDCConfig.builder()
                               .issuer(STANDARD_ISSUER)
                               .clientId(FAST_APP_ID)
                               .clientSecret(FAST_APP_SECRET)
                               .build();
    fastOIDC = OIDC.ssr(fastConfig);
    fastSessionEndpoints = OIDC.sessionEndpoints(fastConfig);
    fastFixture = new FusionAuthFixture(new WebTest(PORT), fastConfig);

    var rotatingConfig = OIDCConfig.builder()
                                   .issuer(STANDARD_ISSUER)
                                   .clientId(ROTATING_APP_ID)
                                   .clientSecret(ROTATING_APP_SECRET)
                                   .build();
    rotatingOIDC = OIDC.ssr(rotatingConfig);
    rotatingSessionEndpoints = OIDC.sessionEndpoints(rotatingConfig);
    rotatingFixture = new FusionAuthFixture(new WebTest(PORT), rotatingConfig);
  }

  private static void assertLoginRedirect(HttpResponse<String> res) {
    assertEquals(res.statusCode(), 302);
    assertEquals(res.headers().firstValue("Location").orElse(null), "/login");
    Cookie returnTo = getCookie(res, "oidc_return_to");
    assertNotNull(returnTo, "Expected oidc_return_to cookie");
    assertEquals(returnTo.getValue(), BASE_URL + "/protected/page");
  }

  @Test
  public void expiredAccessToken_validRefreshToken_refreshSucceeds_andSetsNewAccessTokenCookie() throws Exception {
    // Use case: The fast app issues access tokens that live for one second, so after a two second wait the access token
    // has expired while the refresh token is still valid. The protected page returns 200 and sets an access_token
    // cookie that differs from the original.
    Tokens tokens = fastFixture.login(USER_EMAIL, DEFAULT_PASSWORD);
    assertNotNull(tokens.refreshToken(), "fast app should issue a refresh token");
    Thread.sleep(2000);

    try (var web = new Web()) {
      web.install(fastSessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(fastOIDC.authenticated());
        p.get("/page", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/protected/page", "access_token=" + tokens.accessToken() + "; refresh_token=" + tokens.refreshToken());
      assertEquals(res.statusCode(), 200);

      Cookie newAccess = getCookie(res, "access_token");
      assertNotNull(newAccess, "Expected refreshed access_token cookie");
      assertNotEquals(newAccess.getValue(), tokens.accessToken(), "Refreshed access token should differ from the original");
    }
  }

  @Test
  public void invalidAccessToken_invalidRefreshToken_clearsAuthCookies_redirectsToLogin() throws Exception {
    // Use case: Both the access and refresh token cookies are tampered on an SSR-protected page. The response is a 302
    // to /login with oidc_return_to set to the page URL, and the access_token, id_token and refresh_token cookies are
    // cleared with Max-Age=0.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(ssr.authenticated());
        p.get("/page", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/protected/page", "access_token=tampered; refresh_token=tampered");
      assertLoginRedirect(res);

      for (String name : List.of("access_token", "id_token", "refresh_token")) {
        Cookie c = getCookie(res, name);
        assertNotNull(c, "Expected cleared [" + name + "] cookie");
        assertEquals(c.getMaxAge(), Long.valueOf(0L));
      }
    }
  }

  @Test
  public void invalidAccessToken_noRefreshTokenCookie_clearsAuthCookies_redirectsToLogin() throws Exception {
    // Use case: A tampered access token arrives with no refresh token cookie on the same-site follow-up request (guard
    // param present), so no refresh is possible. The response is a 302 to /login with oidc_return_to set to the page
    // URL without the guard param.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(ssr.authenticated());
        p.get("/page", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      // With no refresh token cookie the first hop is now the SameSite cross-site interstitial (covered by
      // CrossSiteRefreshTest); the guard param represents the same-site follow-up where no refresh is possible.
      HttpResponse<String> res = get("/protected/page?csroidcredirect=1", "access_token=tampered");
      assertLoginRedirect(res);
    }
  }

  @Test
  public void rotationEnabled_refreshIssuesNewRefreshTokenCookie_withRefreshTokenMaxAge() throws Exception {
    // Use case: The rotating app issues one-time-use refresh tokens. A refresh triggered by a tampered access token
    // returns 200 and sets a refresh_token cookie with a new value, a 30 day Max-Age and HttpOnly.
    Tokens tokens = rotatingFixture.login(USER_EMAIL, DEFAULT_PASSWORD);
    assertNotNull(tokens.refreshToken());

    try (var web = new Web()) {
      web.install(rotatingSessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(rotatingOIDC.authenticated());
        p.get("/page", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/protected/page", "access_token=tampered; refresh_token=" + tokens.refreshToken());
      assertEquals(res.statusCode(), 200);

      Cookie newRefresh = getCookie(res, "refresh_token");
      assertNotNull(newRefresh, "Expected refreshed refresh_token cookie");
      assertNotEquals(newRefresh.getValue(), tokens.refreshToken(), "OneTimeUse rotation should issue a different refresh token");
      assertEquals(newRefresh.getMaxAge(), Long.valueOf(Duration.ofDays(30).toSeconds()));
      assertTrue(newRefresh.isHttpOnly());
    }
  }

  @Test
  public void successfulRefresh_setsNewIdTokenCookie() throws Exception {
    // Use case: A tampered access token with a valid refresh token triggers a refresh. The page returns 200 and the
    // response also sets a new id_token cookie, which is left readable by scripts (no HttpOnly).
    Tokens tokens = FIXTURE.login(USER_EMAIL, DEFAULT_PASSWORD);
    assertNotNull(tokens.idToken());

    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(ssr.authenticated());
        p.get("/page", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/protected/page", "access_token=tampered; refresh_token=" + tokens.refreshToken());
      assertEquals(res.statusCode(), 200);

      Cookie newId = getCookie(res, "id_token");
      assertNotNull(newId, "Expected refreshed id_token cookie");
      assertFalse(newId.isHttpOnly(), "id_token should not be HttpOnly");
    }
  }

  @Test
  public void tokenEndpointReturns5xx_clearsAuthCookies_redirectsToLogin() throws Exception {
    // Use case: The IdP's token endpoint answers 500 during a refresh attempt. The response is a 302 to /login with
    // oidc_return_to set to the page URL, and the access_token, id_token and refresh_token cookies are cleared with
    // Max-Age=0.
    try (MockIdP mock = new MockIdP(MOCK_PORT)) {
      OIDC<JWT> mockOIDC = OIDC.ssr(OIDCConfig.builder()
                                              .issuer(mock.issuer())
                                              .clientId("c")
                                              .clientSecret("s")
                                              .build());
      mock.onTokenEndpoint(500, "{\"error\":\"server_error\"}");

      try (var web = new Web()) {
        web.install(OIDC.sessionEndpoints(OIDCConfig.builder()
                                                    .issuer(mock.issuer())
                                                    .clientId("c")
                                                    .clientSecret("s")
                                                    .build()));
        web.prefix("/protected", p -> {
          p.install(mockOIDC.authenticated());
          p.get("/page", (_, res) -> res.setStatus(200));
        });
        web.start(PORT);

        HttpResponse<String> res = get("/protected/page", "access_token=tampered; refresh_token=any");
        assertLoginRedirect(res);

        for (String name : List.of("access_token", "id_token", "refresh_token")) {
          Cookie c = getCookie(res, name);
          assertNotNull(c, "Expected cleared [" + name + "] cookie");
          assertEquals(c.getMaxAge(), Long.valueOf(0L));
        }
      }
    }
  }
}
