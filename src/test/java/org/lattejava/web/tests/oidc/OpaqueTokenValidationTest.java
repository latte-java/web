/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module java.net.http;
import module org.lattejava.jwt;
import module org.lattejava.web;
import module org.testng;

import static org.lattejava.web.tests.oidc.FusionAuthFixture.*;
import static org.testng.Assert.*;

/**
 * Exercises the opaque-access-token path ({@code validateAccessToken=false}), where the authentication middleware
 * validates the token at the IdP's RFC 7662 introspection endpoint rather than decoding it locally. The introspection
 * response is the claims source and supplies the {@code aud} claim for the audience check against the configured
 * client id.
 */
public class OpaqueTokenValidationTest extends BaseOIDCTest {
  private static final int MOCK_PORT = 9099;

  private static OIDC<JWT> opaqueOIDC;
  private static Middleware opaqueSessionEndpoints;

  @BeforeClass
  public static void setupOIDC() {
    // FusionAuth's discovery document does not advertise introspection_endpoint, so it is set explicitly here.
    var config = OIDCConfig.builder()
                           .issuer(STANDARD_ISSUER)
                           .clientId(STANDARD_APP_ID)
                           .clientSecret(STANDARD_APP_SECRET)
                           .introspectionEndpoint(URI.create(FA_BASE_URL + "/oauth2/introspect"))
                           .validateAccessToken(false)
                           .build();
    opaqueOIDC = OIDC.ssr(config);
    opaqueSessionEndpoints = OIDC.sessionEndpoints(config);
  }

  @Test
  public void opaqueMode_audienceMatch_passesThroughToHandler() throws Exception {
    // Use case: An opaque token that introspection reports active for the configured client reaches the handler.
    try (MockIdP mock = new MockIdP(MOCK_PORT)) {
      var mockConfig = OIDCConfig.builder()
                                 .issuer(mock.issuer())
                                 .clientId("c")
                                 .clientSecret("s")
                                 .validateAccessToken(false)
                                 .build();
      OIDC<JWT> mockOIDC = OIDC.ssr(mockConfig);
      mock.onIntrospectEndpoint(200, "{\"active\":true,\"aud\":\"c\"}");

      try (var web = new Web()) {
        web.install(OIDC.sessionEndpoints(mockConfig));
        web.prefix("/protected", p -> {
          p.install(mockOIDC.authenticated());
          p.get("/page", (_, res) -> res.setStatus(200));
        });
        web.start(PORT);

        HttpResponse<String> res = get("/protected/page", "access_token=any-opaque-token");
        assertEquals(res.statusCode(), 200);
      }
    }
  }

  @Test
  public void opaqueMode_audienceMismatch_redirectsToLogin() throws Exception {
    // Use case: An opaque token that introspection reports active for a different client redirects to the login page.
    try (MockIdP mock = new MockIdP(MOCK_PORT)) {
      var mockConfig = OIDCConfig.builder()
                                 .issuer(mock.issuer())
                                 .clientId("c")
                                 .clientSecret("s")
                                 .validateAccessToken(false)
                                 .build();
      OIDC<JWT> mockOIDC = OIDC.ssr(mockConfig);
      mock.onIntrospectEndpoint(200, "{\"active\":true,\"aud\":\"some-other-audience\"}");

      try (var web = new Web()) {
        web.install(OIDC.sessionEndpoints(mockConfig));
        web.prefix("/protected", p -> {
          p.install(mockOIDC.authenticated());
          p.get("/page", (_, res) -> res.setStatus(200));
        });
        web.start(PORT);

        HttpResponse<String> res = get("/protected/page", "access_token=any-opaque-token");
        assertEquals(res.statusCode(), 302);
        assertEquals(res.headers().firstValue("Location").orElse(null), "/login");
      }
    }
  }

  @Test
  public void opaqueMode_customValidatorChecksIntrospectionClaims() throws Exception {
    // Use case: An active token for this client reaches the handler only if its introspected claims pass application policy.
    try (MockIdP mock = new MockIdP(MOCK_PORT); var web = new Web()) {
      var config = OIDCConfig.builder()
                             .issuer(mock.issuer())
                             .clientId("c")
                             .clientSecret("s")
                             .validateAccessToken(false)
                             .accessTokenValidator(jwt -> "admin".equals(jwt.getString("role")))
                             .build();
      var handled = new AtomicInteger();
      web.install(OIDC.sessionEndpoints(config));
      web.prefix("/protected", p -> {
        p.install(OIDC.ssr(config).authenticated());
        p.get("/page", (_, res) -> {
          handled.incrementAndGet();
          res.setStatus(200);
        });
      });
      web.start(PORT);

      // A matching audience alone is insufficient.
      mock.onIntrospectEndpoint(200, """
          {"active":true,"aud":"c","role":"reader"}""");
      var rejected = get("/protected/page", "access_token=reader-token");
      assertEquals(rejected.statusCode(), 302);
      assertEquals(rejected.headers().firstValue("Location").orElseThrow(), "/login");
      assertEquals(handled.get(), 0);

      // The required role admits the request.
      mock.onIntrospectEndpoint(200, """
          {"active":true,"aud":"c","role":"admin"}""");
      assertEquals(get("/protected/page", "access_token=admin-token").statusCode(), 200);
      assertEquals(handled.get(), 1);
    }
  }

  @Test
  public void opaqueMode_inactiveToken_redirectsToLogin() throws Exception {
    // Use case: An opaque token that fails introspection, with no refresh token, redirects to the login page.
    try (var web = new Web()) {
      web.install(opaqueSessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(opaqueOIDC.authenticated());
        p.get("/page", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/protected/page", "access_token=tampered");
      assertEquals(res.statusCode(), 302);
      assertEquals(res.headers().firstValue("Location").orElse(null), "/login");
    }
  }

  @Test
  public void opaqueMode_introspectReturns5xx_returns503() throws Exception {
    // Use case: An introspection server error in opaque mode returns 503 instead of treating the user as logged out.
    try (MockIdP mock = new MockIdP(MOCK_PORT)) {
      var mockConfig = OIDCConfig.builder()
                                 .issuer(mock.issuer())
                                 .clientId("c")
                                 .clientSecret("s")
                                 .validateAccessToken(false)
                                 .build();
      OIDC<JWT> mockOIDC = OIDC.ssr(mockConfig);
      mock.onIntrospectEndpoint(500, "{\"error\":\"server_error\"}");

      try (var web = new Web()) {
        web.install(OIDC.sessionEndpoints(mockConfig));
        web.prefix("/protected", p -> {
          p.install(mockOIDC.authenticated());
          p.get("/page", (_, res) -> res.setStatus(200));
        });
        web.start(PORT);

        HttpResponse<String> res = get("/protected/page", "access_token=any-opaque-token");
        assertEquals(res.statusCode(), 503);
      }
    }
  }

  @Test
  public void opaqueMode_validToken_passesThroughToHandler() throws Exception {
    // Use case: A real access token validated through introspection reaches the protected page.
    String accessToken = FIXTURE.login(USER_EMAIL, DEFAULT_PASSWORD).accessToken();

    try (var web = new Web()) {
      web.install(opaqueSessionEndpoints);
      web.prefix("/protected", p -> {
        p.install(opaqueOIDC.authenticated());
        p.get("/page", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> res = get("/protected/page", "access_token=" + accessToken);
      assertEquals(res.statusCode(), 200);
    }
  }

  @Test(expectedExceptions = IllegalStateException.class)
  public void validateAccessTokenFalse_withoutIntrospectionEndpoint_throwsAtBuild() {
    // Use case: Turning off access token validation without an introspection endpoint throws IllegalStateException at
    // build time.
    OIDCConfig.builder()
              .authorizeEndpoint(URI.create("https://idp.example.com/authorize"))
              .tokenEndpoint(URI.create("https://idp.example.com/token"))
              .userinfoEndpoint(URI.create("https://idp.example.com/userinfo"))
              .jwksEndpoint(URI.create("https://idp.example.com/jwks"))
              .clientId("c")
              .clientSecret("s")
              .validateAccessToken(false)
              .build();
  }
}
