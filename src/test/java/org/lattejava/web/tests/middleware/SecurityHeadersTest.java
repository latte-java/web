/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.middleware;

import module java.base;
import module java.net.http;
import module org.lattejava.web;
import module org.testng;

import org.lattejava.web.tests.*;

import static org.testng.Assert.*;

public class SecurityHeadersTest extends BaseWebTest {
  private static void assertHeader(HttpResponse<?> response, String name, String expected) {
    assertEquals(response.headers().firstValue(name).orElse(null), expected, "Header [" + name + "] mismatch");
  }

  @Test
  public void cspOverload_addsHost() throws Exception {
    // Use case: The CSP builder overload adds a host to style-src on top of the defaults. The header lists the default
    // hosts followed by https://cdn.example.com, and upgrade-insecure-requests is still left out for a localhost
    // request.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults()
                                 .contentSecurityPolicy(CSP.defaults()
                                                           .addStyleSrc("https://cdn.example.com")));
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      String csp = response.headers().firstValue("Content-Security-Policy").orElse(null);
      assertNotNull(csp, "Content-Security-Policy should be set");
      assertTrue(csp.contains("style-src 'self' https://fonts.googleapis.com https://cdn.example.com"),
          "CSP should include the added style-src host: [" + csp + "]");
      // Localhost UIR strip still applies on top of the CSP overload
      assertFalse(csp.contains("upgrade-insecure-requests"),
          "CSP should not contain upgrade-insecure-requests for localhost: [" + csp + "]");
    }
  }

  @Test
  public void cspOverloadNullSuppresses() throws Exception {
    // Use case: Passing a null CSP to the builder overload of contentSecurityPolicy removes the header. The response
    // has no Content-Security-Policy.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults()
                                 .contentSecurityPolicy((CSP) null));
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      assertFalse(response.headers().firstValue("Content-Security-Policy").isPresent(),
          "Content-Security-Policy should be suppressed");
    }
  }

  @Test
  public void nullSuppressesHeader() throws Exception {
    // Use case: Setting strictTransportSecurity to null removes that one header. The response has no
    // Strict-Transport-Security and still has X-Frame-Options: DENY.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults()
                                 .strictTransportSecurity(null));
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      assertFalse(response.headers().firstValue("Strict-Transport-Security").isPresent(),
          "Strict-Transport-Security should be suppressed");
      // Other headers still present
      assertHeader(response, "X-Frame-Options", "DENY");
    }
  }

  @Test
  public void overridesHeaderValue() throws Exception {
    // Use case: The string overload of contentSecurityPolicy replaces the default value. The response carries the
    // custom policy verbatim and X-Frame-Options stays at the default DENY.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults()
                                 .contentSecurityPolicy("default-src 'self'; script-src 'self' 'nonce-xyz'"));
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      assertHeader(response, "Content-Security-Policy", "default-src 'self'; script-src 'self' 'nonce-xyz'");
      // Other headers still at defaults
      assertHeader(response, "X-Frame-Options", "DENY");
    }
  }

  @Test
  public void csp_stripsUpgradeInsecureRequestsForLocalhost() throws Exception {
    // Use case: A request to localhost with the default headers. The CSP omits upgrade-insecure-requests so local plain
    // HTTP keeps working, and the rest of the policy, such as default-src 'self', is intact.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults());
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      String csp = response.headers().firstValue("Content-Security-Policy").orElse(null);
      assertNotNull(csp, "Content-Security-Policy should be set");
      assertFalse(csp.contains("upgrade-insecure-requests"),
          "CSP should not contain upgrade-insecure-requests when host is [localhost]: [" + csp + "]");
      assertTrue(csp.contains("default-src 'self'"),
          "Rest of CSP should be intact: [" + csp + "]");
    }
  }

  @Test
  public void csp_stripsUpgradeInsecureRequestsForLoopbackIP() throws Exception {
    // Use case: A request addressed to 127.0.0.1 instead of localhost. The CSP omits upgrade-insecure-requests for the
    // loopback IP as well and still contains default-src 'self'.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults());
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpRequest request = HttpRequest.newBuilder()
                                       .uri(URI.create("http://127.0.0.1:" + PORT + "/x"))
                                       .GET()
                                       .build();
      HttpResponse<String> response = HttpClient.newHttpClient()
                                                .send(request, HttpResponse.BodyHandlers.ofString());
      String csp = response.headers().firstValue("Content-Security-Policy").orElse(null);
      assertNotNull(csp, "Content-Security-Policy should be set");
      assertFalse(csp.contains("upgrade-insecure-requests"),
          "CSP should not contain upgrade-insecure-requests when host is [127.0.0.1]: [" + csp + "]");
      assertTrue(csp.contains("default-src 'self'"),
          "Rest of CSP should be intact: [" + csp + "]");
    }
  }

  @Test
  public void defaults_emitsAllHeadersWithExpectedValues() throws Exception {
    // Use case: SecurityHeaders.defaults() on a 200 response from localhost. All ten headers are present with their
    // exact default values: HSTS, CSP, X-Content-Type-Options, X-Frame-Options, X-XSS-Protection, Referrer-Policy,
    // Permissions-Policy, and the three Cross-Origin policies.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults());
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      assertEquals(response.statusCode(), 200);
      assertHeader(response, "Strict-Transport-Security", "max-age=31536000; includeSubDomains; preload");
      assertHeader(response, "Content-Security-Policy",
          "default-src 'self'; style-src 'self' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'");
      assertHeader(response, "X-Content-Type-Options", "nosniff");
      assertHeader(response, "X-Frame-Options", "DENY");
      assertHeader(response, "X-XSS-Protection", "0");
      assertHeader(response, "Referrer-Policy", "no-referrer");
      assertHeader(response, "Permissions-Policy",
          "accelerometer=(), camera=(), geolocation=(), gyroscope=(), magnetometer=(), microphone=(), payment=(), usb=()");
      assertHeader(response, "Cross-Origin-Opener-Policy", "same-origin");
      assertHeader(response, "Cross-Origin-Embedder-Policy", "require-corp");
      assertHeader(response, "Cross-Origin-Resource-Policy", "same-origin");
    }
  }

  @Test
  public void handlerCanOverrideHeader() throws Exception {
    // Use case: A handler sets X-Frame-Options itself. Its SAMEORIGIN value reaches the client in place of the
    // middleware default DENY.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults());
      web.get("/x", (_, res) -> {
        res.setHeader("X-Frame-Options", "SAMEORIGIN");
        res.setStatus(200);
      });
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      assertHeader(response, "X-Frame-Options", "SAMEORIGIN");
    }
  }

  @Test
  public void headersPresentOn404() throws Exception {
    // Use case: A request matches no route. The 404 response still carries the security headers, checked here with
    // X-Frame-Options and the default CSP.
    try (var web = new Web()) {
      web.install(SecurityHeaders.defaults());
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/nope");
      assertEquals(response.statusCode(), 404);
      assertHeader(response, "X-Frame-Options", "DENY");
      assertHeader(response, "Content-Security-Policy",
          "default-src 'self'; style-src 'self' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'");
    }
  }

  @Test
  public void upstreamMiddlewareHeaderIsKept() throws Exception {
    // Use case: A middleware installed ahead of SecurityHeaders sets its own value for all ten headers before calling
    // the chain. SecurityHeaders leaves every one alone and the client receives the upstream values.
    try (var web = new Web()) {
      web.install((req, res, chain) -> {
        res.setHeader("Content-Security-Policy", "default-src 'none'");
        res.setHeader("Cross-Origin-Embedder-Policy", "unsafe-none");
        res.setHeader("Cross-Origin-Opener-Policy", "unsafe-none");
        res.setHeader("Cross-Origin-Resource-Policy", "cross-origin");
        res.setHeader("Permissions-Policy", "geolocation=(self)");
        res.setHeader("Referrer-Policy", "origin");
        res.setHeader("Strict-Transport-Security", "max-age=0");
        res.setHeader("X-Content-Type-Options", "foo");
        res.setHeader("X-Frame-Options", "SAMEORIGIN");
        res.setHeader("X-XSS-Protection", "1");
        chain.next(req, res);
      });
      web.install(SecurityHeaders.defaults());
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      assertHeader(response, "Content-Security-Policy", "default-src 'none'");
      assertHeader(response, "Cross-Origin-Embedder-Policy", "unsafe-none");
      assertHeader(response, "Cross-Origin-Opener-Policy", "unsafe-none");
      assertHeader(response, "Cross-Origin-Resource-Policy", "cross-origin");
      assertHeader(response, "Permissions-Policy", "geolocation=(self)");
      assertHeader(response, "Referrer-Policy", "origin");
      assertHeader(response, "Strict-Transport-Security", "max-age=0");
      assertHeader(response, "X-Content-Type-Options", "foo");
      assertHeader(response, "X-Frame-Options", "SAMEORIGIN");
      assertHeader(response, "X-XSS-Protection", "1");
    }
  }

  @Test
  public void empty_emitsOnlyExplicitlySetHeader() throws Exception {
    // Use case: SecurityHeaders.empty() with only X-Frame-Options set. The response has X-Frame-Options: SAMEORIGIN and
    // no Content-Security-Policy, Strict-Transport-Security, or Referrer-Policy.
    try (var web = new Web()) {
      web.install(SecurityHeaders.empty().xFrameOptions("SAMEORIGIN"));
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      assertHeader(response, "X-Frame-Options", "SAMEORIGIN");
      assertFalse(response.headers().firstValue("Content-Security-Policy").isPresent(),
          "Content-Security-Policy should not be emitted by empty()");
      assertFalse(response.headers().firstValue("Strict-Transport-Security").isPresent(),
          "Strict-Transport-Security should not be emitted by empty()");
      assertFalse(response.headers().firstValue("Referrer-Policy").isPresent(),
          "Referrer-Policy should not be emitted by empty()");
    }
  }

  @Test
  public void setterDoesNotMutateReceiver() throws Exception {
    // Use case: SecurityHeaders is immutable. Calling xFrameOptions on the defaults returns a new instance, and
    // installing the original still sends X-Frame-Options: DENY.
    SecurityHeaders base = SecurityHeaders.defaults();
    SecurityHeaders derived = base.xFrameOptions("SAMEORIGIN");
    assertNotSame(base, derived, "Setter must return a new instance");

    try (var web = new Web()) {
      web.install(base);
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/x");
      assertHeader(response, "X-Frame-Options", "DENY");
    }
  }
}
