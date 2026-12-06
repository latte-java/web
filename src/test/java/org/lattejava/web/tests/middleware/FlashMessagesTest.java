/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.middleware;

import module java.base;
import module java.net.http;
import module org.lattejava.http;
import module org.lattejava.web;
import module org.lattejava.web.tests;
import module org.testng;

import static org.testng.Assert.*;

/**
 * Tests the FlashMessages middleware and the Flash wrapper.
 *
 * @author Brian Pontarelli
 */
public class FlashMessagesTest extends BaseWebTest {
  private static final String SPECIAL = "He said \"hi\" \\ ✓ new\nline, \"messages\":[\"x\"]";
  private static final String SPECIAL_TYPE = "type \"quoted\" \\ ✓ {\"info\":[]}";

  private static void assertClearsCookie(HttpResponse<?> response) {
    Cookie cookie = getCookie(response, Flash.COOKIE_NAME);
    assertNotNull(cookie, "Expected a Set-Cookie header that clears the flash cookie");
    assertEquals(cookie.value, "");
    assertEquals(cookie.maxAge, Long.valueOf(0));
  }

  private static void assertNoSetCookie(HttpResponse<?> response) {
    assertTrue(response.headers().allValues("Set-Cookie").isEmpty(),
        "Expected no Set-Cookie header but got " + response.headers().allValues("Set-Cookie"));
  }

  /**
   * Decodes a cookie value the way Flash does, for inspecting the wire format.
   */
  private static String decode(String value) {
    return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
  }

  /**
   * Encodes a JSON document the way Flash does, for hand-crafting cookie values.
   */
  private static String encode(String json) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Builds a Web with the FlashMessages middleware installed globally and a set of routes that add, clear, and render
   * messages. Routes that add a message take it from the {@code X-Message} request header and its type from the
   * {@code X-Type} header, defaulting to {@code info}.
   */
  private static Web flashServer() {
    Web web = new Web();
    web.install(new FlashMessages());
    web.post("/add", (req, res) -> {
      new Flash(req).addMessage(type(req), req.getHeader("X-Message"));
      res.sendRedirect("/page");
    });
    web.post("/add-303", (req, res) -> {
      new Flash(req).addMessage(type(req), req.getHeader("X-Message"));
      res.sendRedirect("/page", 303);
    });
    web.get("/add-and-redirect", (req, res) -> {
      new Flash(req).addMessage(type(req), req.getHeader("X-Message"));
      res.sendRedirect("/page", 307);
    });
    web.get("/add-and-render", (req, res) -> {
      Flash flash = new Flash(req);
      flash.addMessage(type(req), req.getHeader("X-Message"));
      render(flash, res);
    });
    web.get("/add-no-body", (req, res) -> {
      Flash flash = new Flash(req);
      flash.addMessage(type(req), req.getHeader("X-Message"));
      res.setStatus(200);
      res.setHeader("X-Messages", join(flash));
    });
    web.post("/add-special", (req, res) -> {
      new Flash(req).addMessage(SPECIAL_TYPE, SPECIAL);
      res.sendRedirect("/page");
    });
    web.post("/add-stay", (req, res) -> {
      new Flash(req).addMessage(type(req), req.getHeader("X-Message"));
      res.setStatus(200);
    });
    web.post("/add-two", (req, res) -> {
      new Flash(req).addMessage("info", "One").addMessage("info", "Two");
      res.sendRedirect("/page");
    });
    web.post("/clear", (req, res) -> {
      new Flash(req).clear();
      res.sendRedirect("/page");
    });
    web.get("/hop1", (_, res) -> res.sendRedirect("/hop2"));
    web.get("/hop2", (_, res) -> res.sendRedirect("/page"));
    web.get("/page", (req, res) -> render(new Flash(req), res));
    web.get("/page-no-body", (req, res) -> {
      Flash flash = new Flash(req);
      res.setStatus(200);
      res.setHeader("X-Messages", join(flash));
      res.setHeader("X-Has-Messages", String.valueOf(flash.hasMessages()));
    });
    web.get("/redirect", (_, res) -> res.sendRedirect("/page"));
    web.post("/stay", (_, res) -> res.setStatus(200));
    web.start(PORT);
    return web;
  }

  /**
   * Flattens the messages to {@code type:message} pairs joined by {@code |}, types in map order.
   */
  private static String join(Flash flash) {
    return flash.messages()
                .entrySet()
                .stream()
                .flatMap(e -> e.getValue().stream().map(m -> e.getKey() + ":" + m))
                .collect(Collectors.joining("|"));
  }

  private static void render(Flash flash, HTTPResponse res) throws IOException {
    res.setStatus(200);
    res.setContentType("text/plain; charset=utf-8");
    res.getWriter().write(join(flash));
    res.getWriter().flush();
  }

  private static String type(HTTPRequest req) {
    String type = req.getHeader("X-Type");
    return type != null ? type : "info";
  }

  @Test
  public void addMessage_accumulatesAcrossRedirects() {
    // Use case: Three requests in a row each add a message without rendering: a redirecting POST, a redirecting GET
    // (307) with type error, and a POST that returns 200. The next rendering GET shows all three grouped by type as
    // info:One|info:Three|error:Two and the flash cookie is gone.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "One")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      tester.withHeader("X-Message", "Two")
            .withHeader("X-Type", "error")
            .get("/add-and-redirect")
            .assertRedirect(307, "/page")
            .reset(ResetItem.Request);
      tester.withHeader("X-Message", "Three")
            .post("/add-stay")
            .assertStatus(200)
            .reset(ResetItem.Request);

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:One|info:Three|error:Two"));
      assertNull(tester.cookies.get("flash"));
    }
  }

  @Test
  public void addMessage_duringRenderingGET_visibleButNotCarriedForward() {
    // Use case: A GET handler adds a message and renders in the same request. The message shows up in that response
    // body, no Set-Cookie is sent, and the following GET renders an empty body.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Now")
            .get("/add-and-render")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Now"))
            .assertResponse(FlashMessagesTest::assertNoSetCookie)
            .reset(ResetItem.Request);
      assertNull(tester.cookies.get("flash"));

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty);
    }
  }

  @Test
  public void addMessage_groupsByType() {
    // Use case: Three redirecting POSTs add error, success, then error messages. The cookie decodes to JSON with the
    // messages grouped by type in first-seen order, and the rendering GET returns error:One|error:Three|success:Two and
    // clears the cookie.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "One")
            .withHeader("X-Type", "error")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      tester.withHeader("X-Message", "Two")
            .withHeader("X-Type", "success")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      tester.withHeader("X-Message", "Three")
            .withHeader("X-Type", "error")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      assertEquals(decode(tester.cookies.get("flash").value), "{\"messages\":{\"error\":[\"One\",\"Three\"],\"success\":[\"Two\"]}}");

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("error:One|error:Three|success:Two"));
      assertNull(tester.cookies.get("flash"));
    }
  }

  @Test
  public void addMessage_orderPreservedWithinRequest() {
    // Use case: One handler adds two info messages before redirecting. The rendering GET returns them in the order they
    // were added, info:One|info:Two.
    try (var _ = flashServer()) {
      new WebTest(PORT).post("/add-two")
                       .assertRedirect(302, "/page")
                       .reset(ResetItem.Request)
                       .get("/page")
                       .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:One|info:Two"));
    }
  }

  @Test
  public void addMessage_specialCharactersRoundtrip() {
    // Use case: A message and a type containing quotes, backslashes, a newline, non-ASCII text and JSON-looking
    // fragments go through the cookie on a redirect. The rendering GET returns both exactly as they were added.
    try (var _ = flashServer()) {
      new WebTest(PORT).post("/add-special")
                       .assertRedirect(302, "/page")
                       .reset(ResetItem.Request)
                       .get("/page")
                       .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo(SPECIAL_TYPE + ":" + SPECIAL));
    }
  }

  @Test
  public void addMessage_survivesMultipleRedirects() {
    // Use case: A POST adds a message and the browser then follows two more redirects that don't touch the flash.
    // Neither hop sends a Set-Cookie and the cookie value stays identical. The final rendering GET shows info:Saved!
    // and clears the cookie.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Saved!")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      String wire = tester.cookies.get("flash").value;

      tester.get("/hop1")
            .assertRedirect(302, "/hop2")
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      tester.get("/hop2")
            .assertRedirect(302, "/page")
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      assertEquals(tester.cookies.get("flash").value, wire, "Unchanged redirects must not rewrite the cookie");

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Saved!"));
      assertNull(tester.cookies.get("flash"));
    }
  }

  @Test
  public void addMessage_survivesRedirect_consumedByGET() {
    // Use case: The post-redirect-get flow. A POST adds a message and redirects with the flash cookie set. The GET
    // returns 200 with info:Saved! and a Set-Cookie that clears the cookie. A second GET renders an empty body and
    // sends no Set-Cookie.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Saved!")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      assertNotNull(tester.cookies.get("flash"), "The redirect response should set the flash cookie");

      tester.get("/page")
            .assertStatus(200)
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Saved!"))
            .assertResponse(FlashMessagesTest::assertClearsCookie);
      assertNull(tester.cookies.get("flash"), "The rendering GET should clear the flash cookie");

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty)
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
    }
  }

  @Test
  public void clear_discardsPendingMessages() {
    // Use case: Two messages are pending in the cookie when a handler calls clear() and redirects. That response clears
    // the cookie, and the following GET renders an empty body with no Set-Cookie.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Saved!")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      tester.withHeader("X-Message", "Failed!")
            .withHeader("X-Type", "error")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      tester.post("/clear")
            .assertRedirect(302, "/page")
            .assertResponse(FlashMessagesTest::assertClearsCookie);
      assertNull(tester.cookies.get("flash"));

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty)
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
    }
  }

  @Test
  public void cookie_attributes() {
    // Use case: The flash cookie written on a redirect is HttpOnly, SameSite=Lax, Path=/, has no Max-Age (a session
    // cookie), and its value is unpadded Base64URL that decodes to {"messages":{"info":["Saved!"]}}.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Saved!")
            .post("/add")
            .assertRedirect(302, "/page");

      Cookie cookie = tester.cookies.get("flash");
      assertNotNull(cookie);
      assertTrue(cookie.httpOnly, "HttpOnly should be set");
      assertEquals(cookie.sameSite, Cookie.SameSite.Lax);
      assertEquals(cookie.path, "/");
      assertNull(cookie.maxAge, "The flash cookie should be a session cookie");
      assertTrue(cookie.value.matches("[A-Za-z0-9_-]+"), "The cookie value should be Base64URL: [" + cookie.value + "]");
      assertEquals(decode(cookie.value), "{\"messages\":{\"info\":[\"Saved!\"]}}");
    }
  }

  @Test
  public void cookie_handCrafted_isReadable() {
    // Use case: A client sends a flash cookie built by hand as Base64URL JSON with two types. The GET renders
    // info:Hi|info:There|error:Oops in the cookie's order and clears the cookie.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withCookie("flash", encode("{\"messages\":{\"info\":[\"Hi\",\"There\"],\"error\":[\"Oops\"]}}"))
            .get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Hi|info:There|error:Oops"))
            .assertResponse(FlashMessagesTest::assertClearsCookie);
      assertNull(tester.cookies.get("flash"));
    }
  }

  @Test
  public void cookie_handCrafted_nullsDropped() {
    // Use case: A hand-crafted cookie holds null entries inside a list, a null list, and a list holding only null. The
    // nulls and the emptied types are dropped and the GET renders just info:ok.
    try (var _ = flashServer()) {
      new WebTest(PORT).withCookie("flash", encode("{\"messages\":{\"info\":[null,\"ok\",null],\"error\":null,\"warn\":[null]}}"))
                       .get("/page")
                       .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:ok"));
    }
  }

  @Test
  public void cookie_handCrafted_wrongShapes_treatedAsEmpty() {
    // Use case: Hand-crafted cookies hold valid JSON in the wrong shape: non-string list entries, a type mapped to a
    // string, number or object, messages that is an array, string or null, or a top-level array. Each one renders an
    // empty body and the GET clears the cookie.
    try (var _ = flashServer()) {
      for (String json : List.of("{\"messages\":{\"info\":[1,\"ok\"]}}", "{\"messages\":{\"info\":[true]}}",
          "{\"messages\":{\"info\":[\"ok\",{\"a\":1}]}}", "{\"messages\":{\"info\":[\"ok\",[\"nested\"]]}}",
          "{\"messages\":{\"info\":\"ok\"}}", "{\"messages\":{\"info\":1}}", "{\"messages\":{\"info\":{\"a\":[\"ok\"]}}}",
          "{\"messages\":[\"ok\"]}", "{\"messages\":\"ok\"}", "{\"messages\":null}", "[\"ok\"]")) {
        var tester = new WebTest(PORT);
        tester.withCookie("flash", encode(json))
              .get("/page")
              .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty)
              .assertResponse(FlashMessagesTest::assertClearsCookie);
        assertNull(tester.cookies.get("flash"), "Cookie should be cleared for [" + json + "]");
      }
    }
  }

  @Test
  public void cookie_invalidJSON_treatedAsEmpty() {
    // Use case: The cookie is valid Base64URL but decodes to text that isn't JSON or to truncated JSON. The GET renders
    // an empty body and clears the cookie.
    try (var _ = flashServer()) {
      for (String value : List.of(encode("not json"), encode("{\"messages\":{\"info\":[\"unterminated\"]}"))) {
        var tester = new WebTest(PORT);
        tester.withCookie("flash", value)
              .get("/page")
              .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty)
              .assertResponse(FlashMessagesTest::assertClearsCookie);
        assertNull(tester.cookies.get("flash"), "Cookie should be cleared for [" + value + "]");
      }
    }
  }

  @Test
  public void cookie_unreadable_clearedByGET() {
    // Use case: The cookie value isn't valid Base64URL. A rendering GET treats it as no messages, returns an empty
    // body, and clears the cookie.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withCookie("flash", "not!valid!base64")
            .get("/page")
            .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty)
            .assertResponse(FlashMessagesTest::assertClearsCookie);
      assertNull(tester.cookies.get("flash"));
    }
  }

  @Test
  public void cookie_unreadable_leftAloneByNonGET() {
    // Use case: The cookie value isn't valid Base64URL and a POST that doesn't touch the flash returns 200. No
    // Set-Cookie is sent and the bad cookie is left as is. The next rendering GET returns an empty body and clears it.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withCookie("flash", "not!valid!base64")
            .post("/stay")
            .assertStatus(200)
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      assertEquals(tester.cookies.get("flash").value, "not!valid!base64", "The middleware must not touch an unchanged cookie");

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty)
            .assertResponse(FlashMessagesTest::assertClearsCookie);
      assertNull(tester.cookies.get("flash"));
    }
  }

  @Test
  public void cookie_unreadable_replacedWhenMessageAdded() {
    // Use case: The cookie value isn't valid Base64URL and a POST adds a message and redirects. A fresh cookie replaces
    // the unreadable one and the rendering GET returns info:Fresh.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withCookie("flash", "not!valid!base64")
            .withHeader("X-Message", "Fresh")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      Cookie cookie = tester.cookies.get("flash");
      assertNotNull(cookie, "A fresh cookie should replace the unreadable one");
      assertNotEquals(cookie.value, "not!valid!base64");

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Fresh"));
    }
  }

  @Test
  public void flash_messagesAreReadOnly() {
    // Use case: A handler tries to modify what Flash hands back: put() on the messages() map, add() on a list inside
    // that map, and add() on the messages(type) list. All three throw UnsupportedOperationException, which the handler
    // reports with a 418.
    try (var web = new Web()) {
      web.install(new FlashMessages());
      web.get("/page", (req, res) -> {
        Flash flash = new Flash(req).addMessage("info", "one");
        int blocked = 0;
        try {
          flash.messages().put("error", List.of("nope"));
        } catch (UnsupportedOperationException e) {
          blocked++;
        }
        try {
          flash.messages().get("info").add("nope");
        } catch (UnsupportedOperationException e) {
          blocked++;
        }
        try {
          flash.messages("info").add("nope");
        } catch (UnsupportedOperationException e) {
          blocked++;
        }
        res.setStatus(blocked == 3 ? 418 : 200);
      });
      web.start(PORT);

      new WebTest(PORT).get("/page").assertStatus(418);
    }
  }

  @Test
  public void flash_perTypeAccessors() {
    // Use case: A cookie carries info, error, and a warn list holding only null. messages() has the keys info|error,
    // messages("error") returns Two|Three, hasMessages("error") is true, and warn reads as absent with an empty list. A
    // request with no cookie gets empty collections and false from both hasMessages() forms.
    try (var web = new Web()) {
      web.install(new FlashMessages());
      web.get("/page", (req, res) -> {
        Flash flash = new Flash(req);
        res.setStatus(200);
        res.setHeader("X-Types", String.join("|", flash.messages().keySet()));
        res.setHeader("X-Error", String.join("|", flash.messages("error")));
        res.setHeader("X-Has-Error", String.valueOf(flash.hasMessages("error")));
        res.setHeader("X-Has-Warn", String.valueOf(flash.hasMessages("warn")));
        res.setHeader("X-Warn-Size", String.valueOf(flash.messages("warn").size()));
        res.setHeader("X-Has-Any", String.valueOf(flash.hasMessages()));
      });
      web.start(PORT);

      var tester = new WebTest(PORT);
      tester.withCookie("flash", encode("{\"messages\":{\"info\":[\"One\"],\"error\":[\"Two\",\"Three\"],\"warn\":[null]}}"))
            .get("/page")
            .assertHeader("X-Types", "info|error")
            .assertHeader("X-Error", "Two|Three")
            .assertHeader("X-Has-Error", "true")
            .assertHeader("X-Has-Warn", "false")
            .assertHeader("X-Warn-Size", "0")
            .assertHeader("X-Has-Any", "true");

      new WebTest(PORT).get("/page")
                       .assertHeader("X-Types", "")
                       .assertHeader("X-Error", "")
                       .assertHeader("X-Has-Error", "false")
                       .assertHeader("X-Has-Any", "false");
    }
  }

  @Test
  public void flash_rejectsNulls() {
    // Use case: A null type or a null message passed to addMessage, a null type passed to messages(type) or
    // hasMessages(type), and a null request passed to the Flash constructor each throw NullPointerException. The
    // handler reports the four in-request rejections with a 418.
    try (var web = new Web()) {
      web.install(new FlashMessages());
      web.get("/page", (req, res) -> {
        Flash flash = new Flash(req);
        int rejected = 0;
        try {
          flash.addMessage(null, "message");
        } catch (NullPointerException e) {
          rejected++;
        }
        try {
          flash.addMessage("info", null);
        } catch (NullPointerException e) {
          rejected++;
        }
        try {
          flash.messages(null);
        } catch (NullPointerException e) {
          rejected++;
        }
        try {
          flash.hasMessages(null);
        } catch (NullPointerException e) {
          rejected++;
        }
        res.setStatus(rejected == 4 ? 418 : 200);
      });
      web.start(PORT);

      new WebTest(PORT).get("/page").assertStatus(418);
    }
    assertThrows(NullPointerException.class, () -> new Flash(null));
  }

  @Test
  public void flash_sharedWithinRequest() {
    // Use case: Two separate Flash instances are created from the same request. A message added through the first is
    // rendered by the second as info:First.
    try (var web = new Web()) {
      web.install(new FlashMessages());
      web.get("/page", (req, res) -> {
        new Flash(req).addMessage("info", "First");
        render(new Flash(req), res);
      });
      web.start(PORT);

      new WebTest(PORT).get("/page")
                       .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:First"));
    }
  }

  @Test
  public void flash_withoutMiddleware_readsButDoesNotPersist() {
    // Use case: FlashMessages isn't installed. Flash still reads the incoming cookie and shows messages added during
    // the request (info:Carried|info:Now), but no response sets or clears the cookie. A message added before a redirect
    // is lost and a later GET still renders info:Carried.
    try (var web = new Web()) {
      web.get("/add-and-render", (req, res) -> {
        Flash flash = new Flash(req);
        flash.addMessage("info", "Now");
        render(flash, res);
      });
      web.get("/add-and-redirect", (req, res) -> {
        new Flash(req).addMessage("info", "Lost");
        res.sendRedirect("/page");
      });
      web.get("/page", (req, res) -> render(new Flash(req), res));
      web.start(PORT);

      var tester = new WebTest(PORT);
      tester.withCookie("flash", encode("{\"messages\":{\"info\":[\"Carried\"]}}"))
            .get("/add-and-render")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Carried|info:Now"))
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      tester.get("/add-and-redirect")
            .assertRedirect(302, "/page")
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Carried"))
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
    }
  }

  @Test
  public void get_addsWithoutRendering_stillConsumes() {
    // Use case: A GET handler adds a message and returns 200 without writing a body. With no cookie the message is
    // visible in that request, no Set-Cookie is sent, and nothing is stored. With a pending message the handler sees
    // both, the response clears the cookie, and the next GET renders an empty body.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Dropped")
            .get("/add-no-body")
            .assertStatus(200)
            .assertHeader("X-Messages", "info:Dropped")
            .assertResponse(FlashMessagesTest::assertNoSetCookie)
            .reset(ResetItem.Request);
      assertNull(tester.cookies.get("flash"));

      tester.withHeader("X-Message", "Saved!")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);
      tester.withHeader("X-Message", "Dropped")
            .get("/add-no-body")
            .assertStatus(200)
            .assertHeader("X-Messages", "info:Saved!|info:Dropped")
            .assertResponse(FlashMessagesTest::assertClearsCookie)
            .reset(ResetItem.Request);
      assertNull(tester.cookies.get("flash"));

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty);
    }
  }

  @Test
  public void get_noCookie_emitsNoHeaders() {
    // Use case: A GET arrives with no flash cookie and the handler adds nothing. The response is a 200 with an empty
    // body and no Set-Cookie header.
    try (var _ = flashServer()) {
      new WebTest(PORT).get("/page")
                       .assertStatus(200)
                       .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty)
                       .assertResponse(FlashMessagesTest::assertNoSetCookie);
    }
  }

  @Test
  public void get_uncommittedResponse_stillConsumes() {
    // Use case: A message is pending and the GET handler reads it but writes no body, so the response isn't committed
    // when the handler returns. The handler sees info:Saved!, hasMessages() is true, and the response still clears the
    // cookie.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Saved!")
            .post("/add")
            .assertRedirect(302, "/page")
            .reset(ResetItem.Request);

      tester.get("/page-no-body")
            .assertStatus(200)
            .assertHeader("X-Messages", "info:Saved!")
            .assertHeader("X-Has-Messages", "true")
            .assertResponse(FlashMessagesTest::assertClearsCookie);
      assertNull(tester.cookies.get("flash"));
    }
  }

  @Test
  public void handlerException_leavesCookieUntouched() {
    // Use case: A message is pending and two handlers throw, a GET and a POST that added a message first.
    // ExceptionHandler turns both into a 500 with no Set-Cookie, the cookie value is unchanged, and the next rendering
    // GET shows only the original info:Saved!.
    try (var web = new Web()) {
      web.install(new ExceptionHandler(Map.of(RuntimeException.class, (_, res, _) -> res.setStatus(500))));
      web.install(new FlashMessages());
      web.post("/add", (req, res) -> {
        new Flash(req).addMessage("info", "Saved!");
        res.sendRedirect("/page");
      });
      web.get("/boom", (_, _) -> {
        throw new RuntimeException("boom");
      });
      web.post("/boom-add", (req, _) -> {
        new Flash(req).addMessage("error", "Lost");
        throw new RuntimeException("boom");
      });
      web.get("/page", (req, res) -> render(new Flash(req), res));
      web.start(PORT);

      var tester = new WebTest(PORT);
      tester.post("/add").assertRedirect(302, "/page");
      String wire = tester.cookies.get("flash").value;

      tester.get("/boom")
            .assertStatus(500)
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      tester.post("/boom-add")
            .assertStatus(500)
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      assertEquals(tester.cookies.get("flash").value, wire);

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Saved!"));
    }
  }

  @Test
  public void jte_rendersMessages() {
    // Use case: A JTE template renders the flash messages after a redirect. The body has one <li> per message with the
    // type as the class, in insertion order, with the HTML in the message escaped. The cookie is cleared and a second
    // GET renders an empty body.
    try (var web = new Web()) {
      var templates = new JTETemplates(Path.of("src/test/jte"));
      web.install(new FlashMessages());
      web.post("/add", (req, res) -> {
        new Flash(req).addMessage("success", "Saved <b>bold</b>").addMessage("error", "Second");
        res.sendRedirect("/flash");
      });
      web.get("/flash", (req, res) -> templates.html("flash.jte", req, res, Map.of()));
      web.start(PORT);

      var tester = new WebTest(PORT);
      tester.post("/add").assertRedirect(302, "/flash");
      tester.get("/flash")
            .assertStatus(200)
            .assertBodyAs(new StringBodyAsserter(),
                s -> s.equalTo("<li class=\"success\">Saved &lt;b&gt;bold&lt;/b&gt;</li><li class=\"error\">Second</li>"));
      assertNull(tester.cookies.get("flash"));

      tester.get("/flash")
            .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty);
    }
  }

  @Test
  public void nonGET_doesNotConsume() {
    // Use case: A POST that returns 200 adds a message, so the cookie is written without a redirect. A second POST that
    // doesn't touch the flash sends no Set-Cookie and leaves the cookie value unchanged. The next GET renders
    // info:Saved! and clears the cookie.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Saved!")
            .post("/add-stay")
            .assertStatus(200)
            .reset(ResetItem.Request);
      assertNotNull(tester.cookies.get("flash"), "A non-redirecting POST should still write the cookie");
      String wire = tester.cookies.get("flash").value;

      tester.post("/stay")
            .assertStatus(200)
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      assertEquals(tester.cookies.get("flash").value, wire);

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Saved!"));
      assertNull(tester.cookies.get("flash"));
    }
  }

  @Test
  public void redirect_otherStatusesCarryForward() {
    // Use case: A POST adds a message and redirects with a 303, which sets the cookie. A GET that answers with a 302
    // sends no Set-Cookie and leaves the cookie in place. The GET that finally renders shows info:Saved!.
    try (var _ = flashServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Message", "Saved!")
            .post("/add-303")
            .assertRedirect(303, "/page")
            .reset(ResetItem.Request);
      assertNotNull(tester.cookies.get("flash"));

      tester.get("/redirect")
            .assertRedirect(302, "/page")
            .assertResponse(FlashMessagesTest::assertNoSetCookie);
      assertNotNull(tester.cookies.get("flash"), "A redirecting GET must not consume the messages");

      tester.get("/page")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("info:Saved!"));
    }
  }
}
