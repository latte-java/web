/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.middleware;

import module java.base;
import module java.net.http;
import module org.lattejava.web;
import module org.testng;
import java.nio.file.Files;

import org.lattejava.web.tests.*;

import static org.testng.Assert.*;

/**
 * Tests the StaticResources middleware against the files under {@code src/test/projects/static-resources}.
 */
public class StaticResourcesTest extends BaseWebTest {
  private static final DateTimeFormatter HTTP_DATE =
      DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
  private static final Path PROJECT_DIR = Path.of("src/test/projects/static-resources");

  // Helper: parse an HTTP-date header value into an Instant (server uses RFC 1123 format).
  private static Instant parseHTTPDate(String value) {
    return ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
  }

  @Test
  public void baseDir_afterStart_throws() {
    // Use case: Configuration is locked once the server has started. Calling baseDir after start throws
    // IllegalStateException.
    try (var web = new Web()) {
      web.get("/x", (_, res) -> res.setStatus(200));
      web.start(PORT);
      try {
        web.baseDir(PROJECT_DIR);
        org.testng.Assert.fail("Expected IllegalStateException");
      } catch (IllegalStateException expected) {
        // expected
      }
    }
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsPrefixWithTrailingSlash() {
    // Use case: A URL prefix that ends with a slash, such as /assets/, throws IllegalArgumentException.
    new StaticResources("/assets/");
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void constructor_rejectsPrefixWithoutLeadingSlash() {
    // Use case: A URL prefix that does not start with a slash, such as assets, throws IllegalArgumentException.
    new StaticResources("assets");
  }

  @Test
  public void doesNotMatchPrefixWithoutSlashBoundary() throws Exception {
    // Use case: A request for /assetsX is outside the /assets prefix because the prefix only matches at a slash
    // boundary. It falls through to the route and returns 203.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets");
      web.get("/assetsX", (_, res) -> res.setStatus(203));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/assetsX");
      assertEquals(response.statusCode(), 203);
    }
  }

  @Test
  public void explicitSubdirectoryMapping() throws Exception {
    // Use case: The URL prefix /public maps to the subdirectory assets, so the two names differ. /public/app.css serves
    // assets/app.css with a 200, the static resource headers and the file's content.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/public", "assets").start(PORT);

      Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
      HttpResponse<String> response = send("GET", "/public/app.css");
      Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);

      assertStaticResourceHeaders(response, PROJECT_DIR.resolve("assets/app.css"), "text/css", start, end);
      assertEquals(response.body(), "body { color: red; }\n");
    }
  }

  @Test
  public void fallsThrough_forPathsOutsidePrefix() throws Exception {
    // Use case: A request for a path outside the /assets prefix is passed down the chain. /api/foo reaches its route
    // and returns 201.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets");
      web.get("/api/foo", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/api/foo");
      assertEquals(response.statusCode(), 201);
    }
  }

  @Test
  public void filter_canBlockRequest() throws Exception {
    // Use case: A filter rejects any URI that ends in .js. The CSS file is still served as a static resource, and the
    // request for the JS file falls through to the route and returns 202.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR);
      web.install(new StaticResources("/assets", "assets", Duration.ofDays(7),
          (uri, _) -> !uri.endsWith(".js")));
      web.get("/assets/app.js", (_, res) -> res.setStatus(202)); // fall-through target
      web.start(PORT);

      // Filter allows CSS → served
      Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
      HttpResponse<String> css = send("GET", "/assets/app.css");
      Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);
      assertStaticResourceHeaders(css, PROJECT_DIR.resolve("assets/app.css"), "text/css", start, end);

      // Filter blocks JS → falls through to the route
      HttpResponse<String> js = send("GET", "/assets/app.js");
      assertEquals(js.statusCode(), 202);
    }
  }

  @Test
  public void head_returnsHeadersWithoutBody() throws Exception {
    // Use case: A HEAD request for a static file returns 200 with the same content and cache headers as a GET, and an
    // empty body.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets").start(PORT);

      Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
      HttpResponse<String> response = send("HEAD", "/assets/app.css");
      Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);

      assertStaticResourceHeaders(response, PROJECT_DIR.resolve("assets/app.css"), "text/css", start, end);
      assertEquals(response.body(), "");
    }
  }

  @Test
  public void preventsPathTraversal() throws Exception {
    // Use case: The repository's LICENSE exists four directories above the project's base directory, so it is outside
    // the base directory. A request that climbs up to it with ../ segments returns 404.
    Path license = PROJECT_DIR.resolve("../../../../LICENSE");
    assertTrue(Files.exists(license), "Test assumes the repository LICENSE exists at [" + license + "]");
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets").start(PORT);

      // Request that attempts to traverse up out of <baseDir>/assets
      HttpResponse<String> response = send("GET", "/assets/../../../../../LICENSE");
      // HTTPContext.resolve() returns null for escapes → 404
      assertEquals(response.statusCode(), 404);
    }
  }

  @Test
  public void returns304_onIfModifiedSinceAtOrAfterMtime() throws Exception {
    // Use case: A browser revalidates a cached file by sending If-Modified-Since equal to the Last-Modified it got on
    // the first response. The second response is a 304 with an empty body.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets").start(PORT);

      Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
      HttpResponse<String> first = send("GET", "/assets/app.css");
      Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);

      assertStaticResourceHeaders(first, PROJECT_DIR.resolve("assets/app.css"), "text/css", start, end);

      // Second request with If-Modified-Since equal to Last-Modified → 304
      String lastModified = first.headers().firstValue("Last-Modified").orElseThrow();
      HttpResponse<String> second = sendWithHeader("GET", "/assets/app.css", "If-Modified-Since", lastModified);
      assertEquals(second.statusCode(), 304);
      assertEquals(second.body(), "");
    }
  }

  @Test
  public void returns404_forMissingFile() throws Exception {
    // Use case: A request under the /assets prefix for a file that does not exist returns 404.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets").start(PORT);

      HttpResponse<String> response = send("GET", "/assets/does-not-exist");
      assertEquals(response.statusCode(), 404);
    }
  }

  @Test
  public void serves200_onIfModifiedSinceBeforeMtime() throws Exception {
    // Use case: The If-Modified-Since date (year 2000) is older than the file's modification time, so the cached copy
    // is stale. The response is a full 200 with the static resource headers.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets").start(PORT);

      // Well before any checkout of the project files
      String before = HTTP_DATE.format(ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC));

      Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
      HttpResponse<String> response = sendWithHeader("GET", "/assets/app.css", "If-Modified-Since", before);
      Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);

      assertStaticResourceHeaders(response, PROJECT_DIR.resolve("assets/app.css"), "text/css", start, end);
    }
  }

  @Test
  public void servesNestedFile() throws Exception {
    // Use case: A file in a subdirectory under the prefix is served. /assets/sub/nested.txt returns 200 with
    // Content-Type text/plain, the cache headers and the file's content.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets").start(PORT);

      Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
      HttpResponse<String> response = send("GET", "/assets/sub/nested.txt");
      Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);

      assertStaticResourceHeaders(response, PROJECT_DIR.resolve("assets/sub/nested.txt"), "text/plain", start, end);
      assertEquals(response.body(), "nested file\n");
    }
  }

  @Test
  public void serves_fileUnderPrefix() throws Exception {
    // Use case: files("/assets") maps the URL prefix to the assets directory under the base directory. /assets/app.css
    // returns 200 with Content-Type text/css, Content-Length, the 7 day cache headers and the file's content.
    try (var web = new Web()) {
      web.baseDir(PROJECT_DIR).files("/assets").start(PORT);

      Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);
      HttpResponse<String> response = send("GET", "/assets/app.css");
      Instant end = Instant.now().truncatedTo(ChronoUnit.SECONDS);

      assertStaticResourceHeaders(response, PROJECT_DIR.resolve("assets/app.css"), "text/css", start, end);
      assertEquals(response.body(), "body { color: red; }\n");
    }
  }

  // Helper: assert status 200 and all content/cache headers for a static resource response.
  // requestStart/requestEnd bracket the HTTP call and define the acceptable window for the Date header.
  private void assertStaticResourceHeaders(HttpResponse<String> response, Path file, String expectedContentType,
                                           Instant requestStart, Instant requestEnd) throws IOException {
    Instant fileMtime = Files.getLastModifiedTime(file).toInstant().truncatedTo(ChronoUnit.SECONDS);

    assertEquals(response.statusCode(), 200);
    assertEquals(response.headers().firstValue("Content-Type").orElse(null), expectedContentType);
    assertEquals(response.headers().firstValue("Content-Length").orElse(null), String.valueOf(Files.size(file)));
    assertEquals(response.headers().firstValue("Cache-Control").orElse(null),
        "public, max-age=" + Duration.ofDays(7).toSeconds());
    assertEquals(parseHTTPDate(response.headers().firstValue("Last-Modified").orElseThrow()), fileMtime);

    Instant date = parseHTTPDate(response.headers().firstValue("Date").orElseThrow());
    assertTrue(!date.isBefore(requestStart) && !date.isAfter(requestEnd),
        "Date [" + date + "] not in [" + requestStart + ", " + requestEnd + "]");
    assertEquals(parseHTTPDate(response.headers().firstValue("Expires").orElseThrow()),
        date.plus(Duration.ofDays(7)));
  }

  // Helper: send with a custom header
  private HttpResponse<String> sendWithHeader(String method, String path, String name, String value) throws Exception {
    var request = java.net.http.HttpRequest.newBuilder()
                                           .uri(java.net.URI.create(BASE_URL + path))
                                           .header(name, value)
                                           .method(method, java.net.http.HttpRequest.BodyPublishers.noBody())
                                           .build();
    return java.net.http.HttpClient.newHttpClient().send(request, java.net.http.HttpResponse.BodyHandlers.ofString());
  }
}
