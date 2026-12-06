/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module org.lattejava.web;
import module org.testng;

import static org.testng.Assert.*;

public class OIDCConfigTest {
  @Test
  public void builder_allExplicitEndpoints_validatesWithoutIssuer() {
    // Use case: All four endpoints (authorize, token, userinfo, JWKS) are set explicitly and no issuer is given. The
    // build succeeds with a null issuer.
    var config = OIDCConfig.builder()
                           .authorizeEndpoint(URI.create("https://idp/authorize"))
                           .tokenEndpoint(URI.create("https://idp/token"))
                           .userinfoEndpoint(URI.create("https://idp/userinfo"))
                           .jwksEndpoint(URI.create("https://idp/jwks"))
                           .clientId("c").clientSecret("s")
                           .build();
    assertNull(config.issuer());
    assertNotNull(config.authorizeEndpoint());
  }

  @Test
  public void builder_defaults_setSensibleValues() {
    // Use case: Only the issuer, client id and secret are set, pointing at the FusionAuth fixture. Discovery fills in
    // the authorize, JWKS, logout and token endpoints. The defaults are the openid, profile, email and offline_access
    // scopes, validateAccessToken=true and a non-null role extractor.
    var config = OIDCConfig.builder()
                           .issuer("http://localhost:9012/10000000-0000-0000-0000-000000000001")
                           .clientId("my-client")
                           .clientSecret("secret")
                           .build();

    assertEquals(config.authorizeEndpoint(), URI.create("http://localhost:9012/oauth2/authorize"));
    assertEquals(config.jwksEndpoint(), URI.create("http://localhost:9012/.well-known/jwks.json"));
    assertEquals(config.logoutEndpoint(), URI.create("http://localhost:9012/oauth2/logout"));
    assertEquals(config.tokenEndpoint(), URI.create("http://localhost:9012/oauth2/token"));

    assertEquals(config.scopes(), List.of("openid", "profile", "email", "offline_access"));
    assertTrue(config.validateAccessToken());
    assertNotNull(config.roleExtractor());
  }

  @Test
  public void builder_localhostHTTPIssuer_permitted() {
    // Use case: An http:// issuer is allowed when the host is localhost. The build succeeds and keeps the issuer as
    // given.
    var config = OIDCConfig.builder()
                           .issuer("http://localhost:9012/10000000-0000-0000-0000-000000000001")
                           .clientId("c").clientSecret("s")
                           .build();
    assertEquals(config.issuer(), "http://localhost:9012/10000000-0000-0000-0000-000000000001");
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void builder_missingClientId_throws() {
    // Use case: Building with an issuer and a secret but no client id throws IllegalArgumentException.
    OIDCConfig.builder().issuer("https://x").clientSecret("s").build();
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void builder_missingClientSecret_throws() {
    // Use case: Building a confidential client (the default) with no client secret throws IllegalArgumentException.
    OIDCConfig.builder().issuer("https://x").clientId("c").build();
  }

  @Test
  public void builder_publicClient_omitsSecret() {
    // Use case: A public client is built with explicit endpoints and no client secret. The build succeeds,
    // publicClient() is true and clientSecret() is null.
    var config = OIDCConfig.builder()
                           .authorizeEndpoint(URI.create("https://idp/authorize"))
                           .tokenEndpoint(URI.create("https://idp/token"))
                           .userinfoEndpoint(URI.create("https://idp/userinfo"))
                           .jwksEndpoint(URI.create("https://idp/jwks"))
                           .clientId("public-cli")
                           .publicClient(true)
                           .build();
    assertTrue(config.publicClient());
    assertNull(config.clientSecret());
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void builder_publicClient_withIntrospection_throws() {
    // Use case: A public client is configured for introspection with validateAccessToken(false). RFC 7662 introspection
    // needs client authentication, which a public client lacks, so the build throws IllegalArgumentException.
    OIDCConfig.builder()
              .authorizeEndpoint(URI.create("https://idp/authorize"))
              .tokenEndpoint(URI.create("https://idp/token"))
              .userinfoEndpoint(URI.create("https://idp/userinfo"))
              .jwksEndpoint(URI.create("https://idp/jwks"))
              .introspectionEndpoint(URI.create("https://idp/introspect"))
              .clientId("public-cli")
              .publicClient(true)
              .validateAccessToken(false)
              .build();
  }

  @Test
  public void builder_defaults_confidentialClient() {
    // Use case: A config built without calling publicClient() is a confidential client, so publicClient() returns
    // false.
    var config = OIDCConfig.builder()
                           .issuer("http://localhost:9012/10000000-0000-0000-0000-000000000001")
                           .clientId("c").clientSecret("s")
                           .build();
    assertFalse(config.publicClient());
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void builder_neitherIssuerNorAllEndpoints_throws() {
    // Use case: A client id and secret with no issuer and no endpoints throws IllegalArgumentException.
    OIDCConfig.builder().clientId("c").clientSecret("s").build();
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void builder_nonHTTPSIssuer_throws() {
    // Use case: An http:// issuer on a host other than localhost throws IllegalArgumentException.
    OIDCConfig.builder().issuer("http://idp.example.com").clientId("c").clientSecret("s").build();
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void builder_nonHTTPSLogoutEndpoint_throws() {
    // Use case: An explicit logout endpoint that uses http:// on a host other than localhost throws
    // IllegalArgumentException, even though the issuer is HTTPS.
    OIDCConfig.builder()
              .issuer("https://idp").clientId("c").clientSecret("s")
              .logoutEndpoint(URI.create("http://idp.example.com/logout"))
              .build();
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void builder_partialEndpointsNoIssuer_throws() {
    // Use case: Only the authorize and token endpoints are set and there is no issuer to discover the rest from. The
    // build throws IllegalArgumentException.
    OIDCConfig.builder()
              .authorizeEndpoint(URI.create("https://idp/authorize"))
              .tokenEndpoint(URI.create("https://idp/token"))
              .clientId("c").clientSecret("s")
              .build();
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void builder_scopesMissingOpenid_throws() {
    // Use case: A scopes list that leaves out openid throws IllegalArgumentException.
    OIDCConfig.builder()
              .issuer("https://idp").clientId("c").clientSecret("s")
              .scopes(List.of("profile", "email"))
              .build();
  }

  @Test
  public void requiredFields() {
    // Use case: An empty builder throws IllegalArgumentException. So does a builder with a client id and secret but no
    // issuer or endpoints.
    assertThrows(IllegalArgumentException.class, () -> OIDCConfig.builder().build());
    assertThrows(IllegalArgumentException.class,
        () -> OIDCConfig.builder().clientId("c").clientSecret("s").build()); // no issuer/endpoints
  }

  @Test
  public void validateAccessTokenFalseRequiresIntrospection() {
    // Use case: validateAccessToken(false) with explicit endpoints but no introspection endpoint throws
    // IllegalStateException at build time.
    assertThrows(IllegalStateException.class, () -> OIDCConfig.builder()
                                                              .authorizeEndpoint(URI.create("https://idp/auth"))
                                                              .tokenEndpoint(URI.create("https://idp/token"))
                                                              .userinfoEndpoint(URI.create("https://idp/userinfo"))
                                                              .jwksEndpoint(URI.create("https://idp/jwks"))
                                                              .clientId("c").clientSecret("s")
                                                              .validateAccessToken(false)
                                                              .build());
  }
}
