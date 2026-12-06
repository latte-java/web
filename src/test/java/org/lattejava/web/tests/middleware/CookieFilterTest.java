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
    Seen seen = run(CookieFilter.allow("__Host-*", "theme"), MARKETING);
    assertEquals(seen.names, Set.of("__Host-session", "theme"));
    assertEquals(seen.header, "__Host-session=s1; theme=dark");
  }

  @Test
  public void allow_noPatterns_removesEveryCookieAndTheHeader() throws Exception {
    Seen seen = run(CookieFilter.allow(), MARKETING);
    assertEquals(seen.names, Set.of());
    assertNull(seen.header);
  }

  @Test
  public void deny_exactAndPrefix() throws Exception {
    Seen seen = run(CookieFilter.deny("_ga", "_ga_*", "_fbp"), MARKETING);
    assertEquals(seen.names, Set.of("__Host-session", "theme"));
    assertEquals(seen.header, "__Host-session=s1; theme=dark");
  }

  @Test
  public void namesAreCaseSensitive() throws Exception {
    Seen seen = run(CookieFilter.allow("theme"), "Theme=light; theme=dark");
    assertEquals(seen.names, Set.of("theme"));
    assertEquals(seen.header, "theme=dark");
  }

  @Test
  public void nothingRemoved_leavesHeaderUntouched() throws Exception {
    Seen seen = run(CookieFilter.deny("_ga"), "theme=dark;  lang=en");
    assertEquals(seen.names, Set.of("theme", "lang"));
    assertEquals(seen.header, "theme=dark;  lang=en");
  }

  @Test
  public void noCookieHeader_passesThrough() throws Exception {
    Seen seen = run(CookieFilter.allow("theme"), null);
    assertEquals(seen.names, Set.of());
    assertNull(seen.header);
  }

  @Test
  public void of_predicateSeesValues() throws Exception {
    Seen seen = run(CookieFilter.of(c -> c.value.length() <= 4), "short=abcd; long=abcdefghij");
    assertEquals(seen.names, Set.of("short"));
    assertEquals(seen.header, "short=abcd");
  }

  @Test
  public void of_repeatedNameKeepsTheCookieThePredicateAccepts() throws Exception {
    // A browser sends two cookies with the same name when they differ in domain or path.
    Seen seen = run(CookieFilter.of(c -> !c.value.equals("tossed")), "session=tossed; session=real");
    assertEquals(seen.names, Set.of("session"));
    assertEquals(seen.values.get("session"), "real");
    assertEquals(seen.header, "session=real");
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void pattern_rejectsEmpty() {
    CookieFilter.allow("");
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void pattern_rejectsInnerStar() {
    CookieFilter.deny("_ga*_x");
  }

  private Seen run(Middleware filter, String cookieHeader) throws Exception {
    Seen seen = new Seen();
    try (var web = new Web()) {
      web.install(filter);
      web.get("/x", (req, res) -> {
        req.getCookies().forEach(c -> {
          seen.names.add(c.name);
          seen.values.put(c.name, c.value);
        });
        seen.header = req.getHeader("Cookie");
        res.setStatus(204);
      });
      web.start(PORT);

      HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(BASE_URL + "/x")).GET();
      if (cookieHeader != null) {
        builder.header("Cookie", cookieHeader);
      }

      try (HttpClient client = HttpClient.newHttpClient()) {
        HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(response.statusCode(), 204);
      }
    }
    return seen;
  }

  private static final class Seen {
    final Set<String> names = new HashSet<>();
    final Map<String, String> values = new HashMap<>();
    String header;
  }
}
