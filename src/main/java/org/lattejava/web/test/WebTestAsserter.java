/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.test;

import module java.base;
import module java.net.http;
import module org.lattejava.http;

/**
 * The asserter returned from each verb call on {@link WebTest}. Provides assertions over the response and a
 * {@link #reset(ResetItem...)} method that returns the parent {@link WebTest} for issuing the next request.
 * <p>
 * All assertion methods throw {@link AssertionError} with messages formatted to match TestNG's wire format so IDE
 * comparison-failure highlighting works as expected.
 *
 * @author Brian Pontarelli
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public class WebTestAsserter {
  private final HttpResponse<byte[]> response;
  private final WebTest tester;

  /**
   * Creates an asserter for a response.
   *
   * @param tester   The tester that sent the request.
   * @param response The response.
   */
  public WebTestAsserter(WebTest tester, HttpResponse<byte[]> response) {
    this.tester = tester;
    this.response = response;
  }

  /**
   * Feeds the response body into the given asserter and passes it to the consumer, which performs the assertions.
   *
   * @param <T>          The asserter type.
   * @param bodyAsserter The asserter to populate.
   * @param consumer     The consumer that performs assertions on the populated asserter.
   * @return This asserter for chaining.
   */
  public <T extends BodyAsserter> WebTestAsserter assertBodyAs(T bodyAsserter, Consumer<T> consumer) {
    bodyAsserter.body(response.body());
    consumer.accept(bodyAsserter);
    return this;
  }

  /**
   * Asserts that the cookie jar, after applying this response's {@code Set-Cookie} headers, holds a cookie with the
   * given name and value.
   *
   * @param name  The cookie name.
   * @param value The expected cookie value.
   * @return This asserter for chaining.
   */
  public WebTestAsserter assertCookie(String name, String value) {
    Cookie cookie = tester.cookies.get(name);
    String actual = cookie == null ? null : cookie.value;
    Objects.requireNonNull(value, "[value] cannot be null");
    Assertions.assertEquals(actual, value, "Cookie [" + name + "] does not match");
    return this;
  }

  /**
   * Asserts that the named response header equals the given value (using the first value if the header is repeated).
   *
   * @param name     The header name.
   * @param expected The expected value.
   * @return This asserter for chaining.
   */
  public WebTestAsserter assertHeader(String name, String expected) {
    String actual = response.headers().firstValue(name).orElse(null);
    Objects.requireNonNull(expected, "[expected] cannot be null");
    Assertions.assertEquals(actual, expected, "Header [" + name + "] does not match");
    return this;
  }

  /**
   * Asserts that the named response header starts with the given value (using the first value if the header is
   * repeated).
   *
   * @param name     The header name.
   * @param expected The expected value.
   * @return This asserter for chaining.
   */
  public WebTestAsserter assertHeaderStartsWith(String name, String expected) {
    String actual = response.headers().firstValue(name).orElse(null);
    Objects.requireNonNull(expected, "[expected] cannot be null");
    Assertions.assertTrue(actual != null && actual.startsWith(expected), "Header [" + name + "] does not start with [" + expected + "]. The full value is [" + actual + "]");
    return this;
  }

  /**
   * Asserts that the response is a redirect with the given status code and {@code Location} header.
   *
   * @param expectedStatus   The expected status code.
   * @param expectedLocation The expected {@code Location} header value.
   * @return This asserter for chaining.
   */
  public WebTestAsserter assertRedirect(int expectedStatus, String expectedLocation) {
    assertStatus(expectedStatus);
    assertHeader("Location", expectedLocation);
    return this;
  }

  /**
   * Passes the response to the given consumer so the caller can make arbitrary assertions.
   *
   * @param asserter The consumer that performs the assertions.
   * @return This asserter for chaining.
   */
  public WebTestAsserter assertResponse(Consumer<HttpResponse<byte[]>> asserter) {
    asserter.accept(response);
    return this;
  }

  /**
   * Asserts the response status code.
   *
   * @param expected The expected status.
   * @return This asserter for chaining.
   */
  public WebTestAsserter assertStatus(int expected) {
    Assertions.assertEquals(response.statusCode(), expected, "Status code does not match");
    return this;
  }

  /**
   * Resets the cookie jar and any pending request state, then returns the parent tester for the next request.
   *
   * @return The parent tester.
   */
  public WebTest reset() {
    return reset(ResetItem.Cookies, ResetItem.Request);
  }

  /**
   * Resets the specified items, then returns the parent tester for the next request.
   *
   * @param items The items to reset.
   * @return The parent tester.
   */
  public WebTest reset(ResetItem... items) {
    for (ResetItem item : items) {
      switch (item) {
        case Cookies -> tester.clearCookies();
        case HttpClient -> tester.replaceClient();
        case Request -> tester.clearRequestState();
      }
    }
    return tester;
  }

  /**
   * Returns the underlying response for direct access.
   *
   * @return The response.
   */
  public HttpResponse<byte[]> response() {
    return response;
  }
}
