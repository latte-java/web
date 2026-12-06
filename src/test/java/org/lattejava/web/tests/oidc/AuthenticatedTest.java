/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module java.net.http;
import module org.lattejava.web;
import module org.testng;

import static org.lattejava.web.tests.oidc.FusionAuthFixture.*;
import static org.testng.Assert.*;

public class AuthenticatedTest extends BaseOIDCTest {
  @Test
  public void jwt_outsideProtectedRoute_throws() {
    // Use case: OIDC.jwt() is called on a thread where no authentication middleware has bound a JWT. It throws
    // UnauthenticatedException.
    expectThrows(UnauthenticatedException.class, OIDC::jwt);
  }

  @Test
  public void optionalJWT_outsideProtectedRoute_isEmpty() {
    // Use case: OIDC.optionalJWT() is called on a thread where no authentication middleware has bound a JWT. It returns
    // an empty Optional instead of throwing.
    assertTrue(OIDC.optionalJWT().isEmpty());
  }

  @Test
  public void optionalUser_outsideProtectedRoute_isEmpty() {
    // Use case: ssr.optionalUser() is called on a thread where no authentication middleware has bound a JWT. It returns
    // an empty Optional instead of throwing.
    assertTrue(ssr.optionalUser().isEmpty());
  }

  @Test
  public void user_outsideProtectedRoute_throws() {
    // Use case: ssr.user() is called on a thread where no authentication middleware has bound a JWT. It throws
    // UnauthenticatedException.
    expectThrows(UnauthenticatedException.class, ssr::user);
  }

  @Test
  public void validAccessToken_callsHandler_withTranslatedUser() throws Exception {
    // Use case: A browser sends a real FusionAuth access token in the access_token cookie to a route behind
    // ssr.authenticated(). The handler runs, ssr.user() returns the translated user (the JWT subject), and the response
    // is 200 with the standard user's id as the body.
    String accessToken = FIXTURE.login(USER_EMAIL, DEFAULT_PASSWORD).accessToken();

    try (var web = new Web()) {
      web.install(sessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(ssr.authenticated());
        p.get("/me", (_, res) -> {
          String subject = ssr.user();
          res.setStatus(200);
          res.getWriter().write(subject);
        });
      });
      web.start(PORT);

      HttpRequest req = HttpRequest.newBuilder(URI.create(BASE_URL + "/protected/me"))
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
}
