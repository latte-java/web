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

public class OriginChecksTest extends BaseWebTest {
  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsEmptyList() {
    // Use case: An explicit allowed-origins list with no entries throws IllegalArgumentException.
    new OriginChecks(List.of());
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsURIWithFragment() {
    // Use case: An allowed origin must be origin-only. A URI with a fragment throws IllegalArgumentException.
    new OriginChecks(List.of(URI.create("https://example.com#frag")));
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsURIWithPath() {
    // Use case: An allowed origin must be origin-only. A URI with a path such as /admin throws
    // IllegalArgumentException.
    new OriginChecks(List.of(URI.create("https://example.com/admin")));
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsURIWithQuery() {
    // Use case: An allowed origin must be origin-only. A URI with a query string throws IllegalArgumentException.
    new OriginChecks(List.of(URI.create("https://example.com?x=1")));
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsURIWithUserInfo() {
    // Use case: An allowed origin must be origin-only. A URI with user info before the host throws
    // IllegalArgumentException.
    new OriginChecks(List.of(URI.create("https://user@example.com")));
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsURIWithoutHost() {
    // Use case: An allowed origin needs a host. A URI with a scheme and path but no host throws
    // IllegalArgumentException.
    new OriginChecks(List.of(URI.create("https:///path")));
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsURIWithoutScheme() {
    // Use case: An allowed origin needs a scheme. A scheme-relative URI such as //example.com throws
    // IllegalArgumentException.
    new OriginChecks(List.of(URI.create("//example.com")));
  }

  @Test
  public void delete_foreignOrigin_returns403() throws Exception {
    // Use case: DELETE is an unsafe method. With the allowed origin derived from the request, a DELETE whose Origin is
    // another site returns 403 and never reaches the handler.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.delete("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("DELETE", "/x", "Origin", "https://evil.com");
      assertEquals(response.statusCode(), 403);
    }
  }

  @Test
  public void get_foreignOrigin_skipsCheck() throws Exception {
    // Use case: GET is a safe method and is never checked. Even with requireOrigin on and an Origin from another site,
    // the request reaches the handler and returns 201.
    try (var web = new Web()) {
      web.install(new OriginChecks(true));
      web.get("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("GET", "/x", "Origin", "https://evil.com");
      assertEquals(response.statusCode(), 201);
    }
  }

  @Test
  public void head_foreignOrigin_skipsCheck() throws Exception {
    // Use case: HEAD is a safe method and is never checked. A HEAD to a GET route with an Origin from another site
    // reaches the handler and returns 201.
    try (var web = new Web()) {
      web.install(new OriginChecks(true));
      web.get("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("HEAD", "/x", "Origin", "https://evil.com");
      assertEquals(response.statusCode(), 201);
    }
  }

  @Test
  public void options_foreignOrigin_skipsCheck() throws Exception {
    // Use case: OPTIONS is a safe method and is never checked. With requireOrigin on and an Origin from another site,
    // the request reaches the handler and returns 201.
    try (var web = new Web()) {
      web.install(new OriginChecks(true));
      web.options("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("OPTIONS", "/x", "Origin", "https://evil.com");
      assertEquals(response.statusCode(), 201);
    }
  }

  @Test
  public void patch_foreignOrigin_returns403() throws Exception {
    // Use case: PATCH is an unsafe method. With the allowed origin derived from the request, a PATCH whose Origin is
    // another site returns 403.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.patch("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("PATCH", "/x", "Origin", "https://evil.com");
      assertEquals(response.statusCode(), 403);
    }
  }

  @Test
  public void post_autoDerive_withXForwardedHost_passesThrough() throws Exception {
    // Use case: The app sits behind a proxy that sends X-Forwarded-Host and X-Forwarded-Proto. The allowed origin is
    // derived from the forwarded values, so a POST whose Origin is the proxy's public origin returns 201.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      // Proxy rewrites Host and scheme; Origin matches the proxy's public origin.
      HttpRequest request = HttpRequest.newBuilder()
                                       .uri(URI.create(BASE_URL + "/x"))
                                       .header("X-Forwarded-Host", "repo.lattejava.org")
                                       .header("X-Forwarded-Proto", "https")
                                       .header("Origin", "https://repo.lattejava.org")
                                       .method("POST", HttpRequest.BodyPublishers.noBody())
                                       .build();
      HttpResponse<String> response = HttpClient.newHttpClient()
                                                .send(request, HttpResponse.BodyHandlers.ofString());
      assertEquals(response.statusCode(), 201);
    }
  }

  @Test
  public void post_foreignOrigin_autoDerive_returns403() throws Exception {
    // Use case: No allowed origins are configured, so the allowed origin is the request's own base URL. A POST whose
    // Origin is another site returns 403.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("POST", "/x", "Origin", "https://evil.com");
      assertEquals(response.statusCode(), 403);
    }
  }

  @Test
  public void post_foreignOrigin_explicitList_returns403() throws Exception {
    // Use case: Only https://foo.example.com is on the explicit allowed list. A POST from the sibling origin
    // https://bar.example.com returns 403.
    try (var web = new Web()) {
      web.install(new OriginChecks(List.of(URI.create("https://foo.example.com"))));
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("POST", "/x", "Origin", "https://bar.example.com");
      assertEquals(response.statusCode(), 403);
    }
  }

  @Test
  public void post_malformedOrigin_returns403() throws Exception {
    // Use case: A POST whose Origin header cannot be parsed as a URL returns 403.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("POST", "/x", "Origin", "not a url");
      assertEquals(response.statusCode(), 403);
    }
  }

  @Test
  public void post_matchingOrigin_autoDerive_passesThrough() throws Exception {
    // Use case: No allowed origins are configured, so the allowed origin is the request's own base URL. A POST whose
    // Origin equals the server's base URL reaches the handler and returns 201.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("POST", "/x", "Origin", BASE_URL);
      assertEquals(response.statusCode(), 201);
    }
  }

  @Test
  public void post_matchingOrigin_explicitList_passesThrough() throws Exception {
    // Use case: Two origins are on the explicit allowed list. A POST from either one reaches the handler and returns
    // 201.
    try (var web = new Web()) {
      web.install(new OriginChecks(List.of(
          URI.create("https://foo.example.com"),
          URI.create("https://bar.example.com"))));
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> a = sendWithHeader("POST", "/x", "Origin", "https://foo.example.com");
      assertEquals(a.statusCode(), 201);

      HttpResponse<String> b = sendWithHeader("POST", "/x", "Origin", "https://bar.example.com");
      assertEquals(b.statusCode(), 201);
    }
  }

  @Test
  public void post_noOrigin_requireOriginFalse_passesThrough() throws Exception {
    // Use case: requireOrigin is off by default, so a POST with no Origin header (as curl or a build tool would send)
    // reaches the handler and returns 201.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/x");
      assertEquals(response.statusCode(), 201);
    }
  }

  @Test
  public void post_noOrigin_requireOriginTrue_returns403() throws Exception {
    // Use case: With requireOrigin on, a POST that carries no Origin header returns 403.
    try (var web = new Web()) {
      web.install(new OriginChecks(true));
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/x");
      assertEquals(response.statusCode(), 403);
    }
  }

  @Test
  public void post_normalization_caseAndTrailingSlashAndDefaultPort() throws Exception {
    // Use case: Origins are normalized before they are compared with the allowed https://example.com. A trailing slash,
    // an uppercase scheme and host, and an explicit default port 443 all match and return 201.
    try (var web = new Web()) {
      web.install(new OriginChecks(List.of(URI.create("https://example.com"))));
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      // Trailing slash
      assertEquals(sendWithHeader("POST", "/x", "Origin", "https://example.com/").statusCode(), 201);
      // Uppercase scheme and host
      assertEquals(sendWithHeader("POST", "/x", "Origin", "HTTPS://EXAMPLE.COM").statusCode(), 201);
      // Explicit default port
      assertEquals(sendWithHeader("POST", "/x", "Origin", "https://example.com:443").statusCode(), 201);
    }
  }

  @Test
  public void post_originNullLiteral_returns403() throws Exception {
    // Use case: Browsers send the literal Origin value null for opaque origins such as sandboxed frames. A POST with
    // Origin: null returns 403.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.post("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("POST", "/x", "Origin", "null");
      assertEquals(response.statusCode(), 403);
    }
  }

  @Test
  public void put_foreignOrigin_returns403() throws Exception {
    // Use case: PUT is an unsafe method. With the allowed origin derived from the request, a PUT whose Origin is
    // another site returns 403.
    try (var web = new Web()) {
      web.install(new OriginChecks());
      web.put("/x", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = sendWithHeader("PUT", "/x", "Origin", "https://evil.com");
      assertEquals(response.statusCode(), 403);
    }
  }

  private HttpResponse<String> sendWithHeader(String method, String path, String name, String value) throws Exception {
    HttpRequest request = HttpRequest.newBuilder()
                                     .uri(URI.create(BASE_URL + path))
                                     .header(name, value)
                                     .method(method, HttpRequest.BodyPublishers.noBody())
                                     .build();
    return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
  }
}
