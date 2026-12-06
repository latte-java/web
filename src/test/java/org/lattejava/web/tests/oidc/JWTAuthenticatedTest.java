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

public class JWTAuthenticatedTest extends BaseOIDCTest {
  @Test
  public void invalidAccessToken_invalidRefreshToken_clearsAuthCookies_returns401() throws Exception {
    // Use case: An SPA-profile API route receives tampered access and refresh token cookies. The response is a 401 with
    // no Location header or return-to cookie, and the access_token, id_token and refresh_token cookies are cleared with
    // Max-Age=0.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/api", p -> {
        p.install(spa.authenticated());
        p.get("/me", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/api/me", "access_token=tampered; refresh_token=tampered");
      assertEquals(res.statusCode(), 401);
      assertNull(res.headers().firstValue("Location").orElse(null));
      assertNull(getCookie(res, "oidc_return_to"), "401 path should not set the return-to cookie");

      for (String name : List.of("access_token", "id_token", "refresh_token")) {
        Cookie c = getCookie(res, name);
        assertNotNull(c, "Expected cleared [" + name + "] cookie");
        assertEquals(c.getMaxAge(), Long.valueOf(0L));
      }
    }
  }

  @Test
  public void noAccessTokenCookie_returns401() throws Exception {
    // Use case: An SPA-profile API route is called with no cookies at all. The response is a 401 with no Location
    // header and no return-to cookie.
    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/api", p -> {
        p.install(spa.authenticated());
        p.get("/me", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/api/me", null);
      assertEquals(res.statusCode(), 401);
      assertNull(res.headers().firstValue("Location").orElse(null));
      assertNull(getCookie(res, "oidc_return_to"), "401 path should not set the return-to cookie");
    }
  }

  @Test
  public void validAccessToken_callsHandler_withTranslatedUser() throws Exception {
    // Use case: A request carries a valid access token cookie from a real FusionAuth login. The handler runs and
    // returns 200, and spa.user() yields the user translated from the JWT, here its subject (the standard user's id).
    String accessToken = FIXTURE.login(USER_EMAIL, DEFAULT_PASSWORD).accessToken();

    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/api", p -> {
        p.install(spa.authenticated());
        p.get("/me", (_, res) -> {
          String subject = spa.user();
          res.setStatus(200);
          res.getWriter().write(subject);
        });
      });
      web.start(PORT);

      HttpRequest req = HttpRequest.newBuilder(URI.create(BASE_URL + "/api/me"))
                                   .header("Cookie", "access_token=" + accessToken)
                                   .GET()
                                   .build();
      try (var client = HttpClient.newHttpClient()) {
        HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());

        assertEquals(res.statusCode(), 200);
        assertEquals(res.body(), STANDARD_USER_ID);
      }
    }
  }

  @Test
  public void validRefreshToken_refreshSucceeds_callsHandler() throws Exception {
    // Use case: The access token cookie is tampered but the refresh token cookie is valid. The middleware refreshes the
    // session, the handler returns 200, and a new access_token cookie is set.
    Tokens tokens = FIXTURE.login(USER_EMAIL, DEFAULT_PASSWORD);
    assertNotNull(tokens.refreshToken());

    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/api", p -> {
        p.install(spa.authenticated());
        p.get("/me", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/api/me", "access_token=tampered; refresh_token=" + tokens.refreshToken());
      assertEquals(res.statusCode(), 200);

      Cookie newAccess = getCookie(res, "access_token");
      assertNotNull(newAccess, "Expected refreshed access_token cookie");
      assertNotEquals(newAccess.getValue(), "tampered");
    }
  }
}
