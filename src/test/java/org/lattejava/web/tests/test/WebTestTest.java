/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.test;

import module java.base;
import module org.lattejava.web;
import module org.lattejava.web.tests;
import module org.testng;

import org.lattejava.web.test.json.*;

@Test
public class WebTestTest extends BaseWebTest {
  private static Web echoServer() {
    Web web = new Web();
    web.post("/echo", (req, res) -> {
      String contentType = req.getHeader("Content-Type");
      if (contentType != null) {
        res.setHeader("X-Content-Type", contentType);
      }
      byte[] body = req.getBodyBytes();
      res.setStatus(200);
      if (body != null && body.length > 0) {
        res.getOutputStream().write(body);
      }
    });
    web.start(PORT);
    return web;
  }

  @Test
  public void form_clearRequestStateResetsForm() {
    // Use case: A form field is added and then clearRequestState() is called before the request. The POST goes out with
    // no body, so the echo server returns an empty response.
    try (var _ = echoServer()) {
      var tester = new WebTest(PORT);
      tester.withFormField("a", "1");
      tester.clearRequestState();

      var string = new StringBodyAsserter();
      tester.post("/echo")
            .assertBodyAs(string, StringBodyAsserter::isEmpty);
    }
  }

  @Test
  public void form_repeatedKeysPreserved() {
    // Use case: The same form field name is added twice. Both values are sent in order as k=a&k=b with a
    // form-urlencoded Content-Type.
    try (var _ = echoServer()) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withFormField("k", "a")
                       .withFormField("k", "b")
                       .post("/echo")
                       .assertHeader("X-Content-Type", "application/x-www-form-urlencoded")
                       .assertBodyAs(string, s -> s.equalTo("k=a&k=b"));
    }
  }

  @Test
  public void form_specialCharactersAreEncoded() {
    // Use case: Form field names and values hold a space, &, = and a non-ASCII character. The body is URL-encoded as
    // k+1=a%26b%3Dc&u=%C3%A9.
    try (var _ = echoServer()) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withFormField("k 1", "a&b=c")
                       .withFormField("u", "é")
                       .post("/echo")
                       .assertBodyAs(string, s -> s.equalTo("k+1=a%26b%3Dc&u=%C3%A9"));
    }
  }

  @Test
  public void form_userContentTypeRespected() {
    // Use case: The test sets its own Content-Type with a charset before adding a form field. The request keeps that
    // header instead of the default and still sends the encoded form body.
    try (var _ = echoServer()) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withHeader("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                       .withFormField("name", "Brian")
                       .post("/echo")
                       .assertHeader("X-Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                       .assertBodyAs(string, s -> s.equalTo("name=Brian"));
    }
  }

  @Test
  public void form_withBodyAfterFormWins() {
    // Use case: A form field is set and then withBody() is called. The raw body replaces the form, so the server
    // receives raw=payload with the text/plain Content-Type the test set.
    try (var _ = echoServer()) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withFormField("ignored", "true")
                       .withBody("raw=payload")
                       .withHeader("Content-Type", "text/plain")
                       .post("/echo")
                       .assertHeader("X-Content-Type", "text/plain")
                       .assertBodyAs(string, s -> s.equalTo("raw=payload"));
    }
  }

  @Test
  public void form_withFormAfterBodyWins() {
    // Use case: A raw body is set and then a form field is added. The form replaces the raw body, so the server
    // receives yes=this with a form-urlencoded Content-Type.
    try (var _ = echoServer()) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withBody("not-this")
                       .withFormField("yes", "this")
                       .post("/echo")
                       .assertHeader("X-Content-Type", "application/x-www-form-urlencoded")
                       .assertBodyAs(string, s -> s.equalTo("yes=this"));
    }
  }

  @Test
  public void form_withFormEncodesMultipleFields() {
    // Use case: withForm() is given an ordered map of two fields. They are sent in map order as a=1&b=2 with a
    // form-urlencoded Content-Type.
    try (var _ = echoServer()) {
      var string = new StringBodyAsserter();
      var form = new LinkedHashMap<String, String>(); // Required to maintain order
      form.put("a", "1");
      form.put("b", "2");
      new WebTest(PORT).withForm(form)
                       .post("/echo")
                       .assertHeader("X-Content-Type", "application/x-www-form-urlencoded")
                       .assertBodyAs(string, s -> s.equalTo("a=1&b=2"));
    }
  }

  @Test
  public void form_withFormFieldEncodesAndSetsContentType() {
    // Use case: A single withFormField() call is enough to send name=Brian and to set the Content-Type to
    // application/x-www-form-urlencoded.
    try (var _ = echoServer()) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withFormField("name", "Brian")
                       .post("/echo")
                       .assertHeader("X-Content-Type", "application/x-www-form-urlencoded")
                       .assertBodyAs(string, s -> s.equalTo("name=Brian"));
    }
  }

  @Test
  public void form_withFormReplacesPriorFields() {
    // Use case: A form field is added and then withForm() is called with a new map. The earlier field is dropped and
    // only only=this is sent.
    try (var _ = echoServer()) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withFormField("gone", "yes")
                       .withForm(Map.of("only", "this"))
                       .post("/echo")
                       .assertBodyAs(string, s -> s.equalTo("only=this"));
    }
  }

  @Test
  public void simple() {
    // Use case: One WebTest instance makes four GET requests in a single chain, calling reset() for cookies and the
    // HTTP client between them. The body is asserted with equalTo, with chained contains calls, and with a JSON
    // asserter that checks a pointer and the whole document.
    try (var _ = new Web().get("/", (_, res) -> res.getWriter().write("Hello, World!"))
                          .get("/json", (_, res) -> res.getWriter().write("{\"foo\": \"bar\"}"))
                          .start(PORT)) {
      var string = new StringBodyAsserter();
      var json = new JSONBodyAsserter();
      var tester = new WebTest(PORT);
      tester.withURLParameter("foo", "bar")
            .withHeader("Header", "Value")
            .get("/")
            .assertBodyAs(string, s -> s.equalTo("Hello, World!"))

            // Second request
            .reset(ResetItem.Cookies, ResetItem.HttpClient)
            .withURLParameter("one", "two")
            .get("/")
            .assertBodyAs(string, s -> s.equalTo("Hello, World!"))

            // Complex body assertion
            .reset(ResetItem.Cookies, ResetItem.HttpClient)
            .withURLParameter("one", "two")
            .get("/")
            .assertBodyAs(string, s -> s.contains("Hello")
                                        .contains("World!"))

            // Custom body assertion
            .reset(ResetItem.Cookies, ResetItem.HttpClient)
            .withURLParameter("one", "two")
            .get("/json")
            .assertBodyAs(json, j -> j.hasElement("/foo")
                                      .equalTo("{\"foo\": \"bar\"}"));
    }
  }

  @Test
  public void url_parametersSendKeyAndValue() {
    // Use case: Two URL parameters are added to a GET. The server sees them in order as the query string
    // foo=bar&one=two.
    try (var _ = new Web().get("/echo", (req, res) -> res.getWriter().write(req.getQueryString())).start(PORT)) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withURLParameter("foo", "bar")
                       .withURLParameter("one", "two")
                       .get("/echo")
                       .assertBodyAs(string, s -> s.equalTo("foo=bar&one=two"));
    }
  }

  @Test
  public void url_specialCharactersAreEncoded() {
    // Use case: URL parameter names and values hold a space, &, = and a non-ASCII character. The query string is
    // URL-encoded as k+1=a%26b%3Dc&u=%C3%A9.
    try (var _ = new Web().get("/echo", (req, res) -> res.getWriter().write(req.getQueryString())).start(PORT)) {
      var string = new StringBodyAsserter();
      new WebTest(PORT).withURLParameter("k 1", "a&b=c")
                       .withURLParameter("u", "é")
                       .get("/echo")
                       .assertBodyAs(string, s -> s.equalTo("k+1=a%26b%3Dc&u=%C3%A9"));
    }
  }
}
