/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.test;

import module java.base;
import module org.lattejava.web;
import module org.testng;

import static org.testng.Assert.*;

@Test
public class StringBodyAsserterTest {

  @Test
  public void chaining_multipleAssertions() {
    // Use case: Every assertion returns the asserter, so contains, doesNotContain, matches, notEqualTo and isNotEmpty
    // chain in one expression and all pass for the same body.
    asserterFor("Hello, World!")
        .contains("Hello")
        .contains("World")
        .doesNotContain("Goodbye")
        .matches(".*World.*")
        .notEqualTo("Goodbye")
        .isNotEmpty();
  }

  @Test
  public void contains_absentFails() {
    // Use case: The body does not hold the substring. contains fails with "Body does not contain substring".
    var asserter = asserterFor("Hello");
    expectAssertionError(() -> asserter.contains("World"), "Body does not contain substring");
  }

  @Test
  public void contains_nullBodyFails() {
    // Use case: The asserter is bound to a null body. contains fails with "Body does not contain substring" rather than
    // a NullPointerException.
    var asserter = new StringBodyAsserter();
    asserter.body(null);
    expectAssertionError(() -> asserter.contains("anything"), "Body does not contain substring");
  }

  @Test
  public void contains_present() {
    // Use case: contains passes for substrings at the start, in the middle and at the end of the body, including
    // punctuation.
    asserterFor("Hello, World!")
        .contains("Hello")
        .contains("World")
        .contains(", ");
  }

  @Test
  public void doesNotContain_absent() {
    // Use case: The body holds neither substring, so the chained doesNotContain calls pass.
    asserterFor("Hello").doesNotContain("World")
                        .doesNotContain("Goodbye");
  }

  @Test
  public void doesNotContain_nullBodyPasses() {
    // Use case: The asserter is bound to a null body. doesNotContain passes because a null body contains nothing.
    var asserter = new StringBodyAsserter();
    asserter.body(null);
    asserter.doesNotContain("anything");
  }

  @Test
  public void doesNotContain_presentFails() {
    // Use case: The body holds the substring. doesNotContain fails with "Body unexpectedly contains substring [World]".
    var asserter = asserterFor("Hello, World!");
    expectAssertionError(() -> asserter.doesNotContain("World"),
        "Body unexpectedly contains substring [World]");
  }

  @Test
  public void equalTo_emptyMatchesEmpty() {
    // Use case: A zero-length body equals the empty string.
    asserterFor("").equalTo("");
  }

  @Test
  public void equalTo_match() {
    // Use case: The body decodes to exactly the expected string, so equalTo passes.
    asserterFor("Hello, World!").equalTo("Hello, World!");
  }

  @Test
  public void equalTo_mismatchUsesTestNGFormat() {
    // Use case: The body differs from the expected string. equalTo fails with the TestNG style message "Body does not
    // match - expected [Goodbye] but found [Hello]".
    var asserter = asserterFor("Hello");
    expectAssertionError(() -> asserter.equalTo("Goodbye"),
        "Body does not match - expected [Goodbye] but found [Hello]");
  }

  @Test
  public void equalTo_nullBodyFailsWithFormat() {
    // Use case: The asserter is bound to a null body. equalTo fails with a message that contains "expected [Hello] but
    // found [null]".
    var asserter = new StringBodyAsserter();
    asserter.body(null);
    expectAssertionError(() -> asserter.equalTo("Hello"),
        "expected [Hello] but found [null]");
  }

  @Test
  public void isEmpty_emptyPasses() {
    // Use case: A zero-length body passes isEmpty.
    asserterFor("").isEmpty();
  }

  @Test
  public void isEmpty_nonEmptyFails() {
    // Use case: The body has content. isEmpty fails with "Body is not empty".
    var asserter = asserterFor("Hello");
    expectAssertionError(asserter::isEmpty, "Body is not empty");
  }

  @Test
  public void isEmpty_nullPasses() {
    // Use case: The asserter is bound to a null body. isEmpty treats null as empty and passes.
    var asserter = new StringBodyAsserter();
    asserter.body(null);
    asserter.isEmpty();
  }

  @Test
  public void isNotEmpty_emptyFails() {
    // Use case: A zero-length body fails isNotEmpty with "Body is empty".
    var asserter = asserterFor("");
    expectAssertionError(asserter::isNotEmpty, "Body is empty");
  }

  @Test
  public void isNotEmpty_nonEmptyPasses() {
    // Use case: The body has content, so isNotEmpty passes.
    asserterFor("Hello").isNotEmpty();
  }

  @Test
  public void isNotEmpty_nullFails() {
    // Use case: The asserter is bound to a null body. isNotEmpty treats null as empty and fails with "Body is empty".
    var asserter = new StringBodyAsserter();
    asserter.body(null);
    expectAssertionError(asserter::isNotEmpty, "Body is empty");
  }

  @Test
  public void matches_anchorBehaviorIsFullMatch() {
    // Use case: The regex matches only the middle of the body. matches requires the entire body to match the pattern,
    // so it fails with "Body does not match regex".
    var asserter = asserterFor("prefix-hello-123-suffix");
    expectAssertionError(() -> asserter.matches("[a-z]+-\\d+"),
        "Body does not match regex");
  }

  @Test
  public void matches_fullMatch() {
    // Use case: The regex matches the entire body, so matches passes.
    asserterFor("hello-123").matches("[a-z]+-\\d+");
  }

  @Test
  public void matches_nullBodyFails() {
    // Use case: The asserter is bound to a null body. matches fails with "Body does not match regex [.*]" even for a
    // pattern that accepts any string.
    var asserter = new StringBodyAsserter();
    asserter.body(null);
    expectAssertionError(() -> asserter.matches(".*"), "Body does not match regex [.*]");
  }

  @Test
  public void notEqualTo_different() {
    // Use case: The body differs from the given string, so notEqualTo passes.
    asserterFor("Hello").notEqualTo("Goodbye");
  }

  @Test
  public void notEqualTo_sameFailsWithFormat() {
    // Use case: The body equals the given string. notEqualTo fails with "Body unexpectedly matches - did not expect
    // [Hello] but found [Hello]".
    var asserter = asserterFor("Hello");
    expectAssertionError(() -> asserter.notEqualTo("Hello"),
        "Body unexpectedly matches - did not expect [Hello] but found [Hello]");
  }

  @Test
  public void rebody_overridesPreviousBytes() {
    // Use case: One asserter is reused for a second response. After body() is called again, assertions see only the new
    // bytes and nothing from the first body.
    var asserter = asserterFor("first");
    asserter.equalTo("first");

    asserter.body("second".getBytes(StandardCharsets.UTF_8));
    asserter.equalTo("second")
            .doesNotContain("first");
  }

  @Test
  public void utf8Decoding_handlesNonASCII() {
    // Use case: The body bytes are the UTF-8 encoding of a string with accented, punctuation and Japanese characters.
    // The asserter decodes them back to the same characters, so equalTo and contains pass.
    String original = "café — 日本語";
    var asserter = new StringBodyAsserter();
    asserter.body(original.getBytes(StandardCharsets.UTF_8));
    asserter.equalTo(original)
            .contains("café")
            .contains("日本語");
  }

  private StringBodyAsserter asserterFor(String body) {
    var asserter = new StringBodyAsserter();
    asserter.body(body.getBytes(StandardCharsets.UTF_8));
    return asserter;
  }

  private void expectAssertionError(Runnable runnable, String expectedMessageFragment) {
    try {
      runnable.run();
      fail("Expected an AssertionError but none was thrown");
    } catch (AssertionError e) {
      String message = e.getMessage();
      assertNotNull(message, "AssertionError message must not be null");
      assertTrue(message.contains(expectedMessageFragment),
          "AssertionError message [" + message + "] does not contain expected fragment ["
              + expectedMessageFragment + "]");
    }
  }
}
