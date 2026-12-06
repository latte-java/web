/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.middleware;

import module java.base;
import module java.net.http;
import module org.lattejava.http;
import module org.lattejava.web;
import module org.testng;

import org.lattejava.web.tests.*;

import static org.testng.Assert.*;

/**
 * Tests the CookieFilter middleware.
 *
 * @author Daniel DeGroff
 */
public class CookieFilterTest extends BaseWebTest {
  private static final String MARKETING = "_ga=GA1.1.123; _ga_ABC123=GS1.1.456; __Host-session=s1; _fbp=fb.1; theme=dark";

  @Test
  public void allow_exactAndPrefix() throws Exception {
    HTTPRequest req = run(CookieFilter.allow("__Host-*", "theme"), MARKETING);
    assertEquals(names(req), Set.of("__Host-session", "theme"));
    assertEquals(req.getHeader("Cookie"), "__Host-session=s1; theme=dark");
  }

  @Test
  public void allow_noPatterns_removesEveryCookieAndTheHeader() throws Exception {
    HTTPRequest req = run(CookieFilter.allow(), MARKETING);
    assertEquals(names(req), Set.of());
    assertNull(req.getHeader("Cookie"));
  }

  @Test
  public void allow_removesNamelessCookie() throws Exception {
    HTTPRequest req = run(CookieFilter.allow("theme"), "nameless; theme=dark; =alsoNameless");
    assertEquals(req.getHeader("Cookie"), "theme=dark");
  }

  @Test
  public void deny_exactAndPrefix() throws Exception {
    HTTPRequest req = run(CookieFilter.deny("_ga", "_ga_*", "_fbp"), MARKETING);
    assertEquals(names(req), Set.of("__Host-session", "theme"));
    assertEquals(req.getHeader("Cookie"), "__Host-session=s1; theme=dark");
  }

  @Test
  public void deny_keepsEmptyValueCookieAsSent() throws Exception {
    HTTPRequest req = run(CookieFilter.deny("_ga"), "_ga=GA1; empty=; theme=dark");
    assertEquals(req.getHeader("Cookie"), "empty=; theme=dark");
    assertEquals(names(req), Set.of("theme"));
  }

  @Test
  public void duplicateNames_areAllRemoved() throws Exception {
    HTTPRequest req = run(CookieFilter.deny("_ga"), "_ga=one; theme=dark; _ga=two");
    assertEquals(names(req), Set.of("theme"));
    assertEquals(req.getHeader("Cookie"), "theme=dark");
  }

  @Test
  public void multipleCookieHeaders_areMergedIntoOne() throws Exception {
    // HTTP/2 clients may split cookies across several Cookie header fields.
    HTTPRequest req = run(CookieFilter.allow("theme", "lang"), "_ga=GA1; theme=dark", "lang=en; _fbp=fb.1");
    assertEquals(names(req), Set.of("theme", "lang"));
    assertEquals(req.getHeaders("Cookie"), List.of("theme=dark; lang=en"));
  }

  @Test
  public void namesAreCaseSensitive() throws Exception {
    HTTPRequest req = run(CookieFilter.allow("theme"), "Theme=light; theme=dark");
    assertEquals(names(req), Set.of("theme"));
    assertEquals(req.getHeader("Cookie"), "theme=dark");
  }

  @Test
  public void noCookieHeader_passesThrough() throws Exception {
    HTTPRequest req = run(CookieFilter.allow("theme"));
    assertEquals(names(req), Set.of());
    assertNull(req.getHeader("Cookie"));
  }

  @Test
  public void nothingRemoved_leavesHeaderUntouched() throws Exception {
    HTTPRequest req = run(CookieFilter.deny("_ga"), "theme=dark;  lang=en");
    assertEquals(names(req), Set.of("theme", "lang"));
    assertEquals(req.getHeader("Cookie"), "theme=dark;  lang=en");
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void pattern_rejectsEmpty() {
    CookieFilter.allow("");
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void pattern_rejectsInnerStar() {
    CookieFilter.deny("_ga*_x");
  }

  @Test
  public void throughTheServer() throws Exception {
    Set<String> seen = new HashSet<>();
    try (var web = new Web()) {
      web.install(CookieFilter.allow("__Host-*", "theme"));
      web.get("/x", (req, res) -> {
        req.getCookies().forEach(c -> seen.add(c.name));
        res.setHeader("X-Cookie", req.getHeader("Cookie"));
        res.setStatus(204);
      });
      web.start(PORT);

      try (HttpClient client = HttpClient.newHttpClient()) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL + "/x")).GET().header("Cookie", MARKETING).build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(response.statusCode(), 204);
        assertEquals(response.headers().firstValue("X-Cookie").orElse(null), "__Host-session=s1; theme=dark");
      }
    }

    assertEquals(seen, Set.of("__Host-session", "theme"));
  }

  private Set<String> names(HTTPRequest req) {
    Set<String> names = new HashSet<>();
    req.getCookies().forEach(c -> names.add(c.name));
    return names;
  }

  private HTTPRequest run(Middleware filter, String... cookieHeaders) throws Exception {
    var req = new HTTPRequest();
    for (String header : cookieHeaders) {
      req.addHeader("Cookie", header);
    }

    boolean[] called = {false};
    filter.handle(req, new HTTPResponse(), (_, _) -> called[0] = true);
    assertTrue(called[0], "The filter must always continue the chain");
    return req;
  }
}
