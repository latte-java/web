/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests;

import module org.lattejava.web;
import module org.testng;

import static org.testng.Assert.*;

@SuppressWarnings("resource")
public class ValidationTest {

  // -------------------------------------------------------------------------
  // Path validation — registration throws IllegalArgumentException
  // -------------------------------------------------------------------------

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_blankMethodEntry_throws() {
    // Use case: A method list containing a whitespace-only entry is rejected at registration with
    // IllegalArgumentException.
    new Web().route(java.util.List.of("  "), "/test", (_, _) -> {
    });
  }

  @Test
  public void route_conflictingParamNames_throws() {
    // Use case: /users/{id} is registered, then /users/{userId} tries to give the same segment position a different
    // parameter name. The second registration throws IllegalStateException.
    var web = new Web();
    web.get("/users/{id}", (_, res) -> res.setStatus(200));
    try {
      web.get("/users/{userId}", (_, res) -> res.setStatus(200));
      fail("Expected IllegalStateException");
    } catch (IllegalStateException expected) {
      // expected
    }
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_duplicateParamNames_throws() {
    // Use case: A path spec that uses the same parameter name twice (/users/{id}/posts/{id}) is rejected with
    // IllegalArgumentException.
    new Web().get("/users/{id}/posts/{id}", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalStateException.class)
  public void route_duplicateRegistration_throws() {
    // Use case: Registering a second handler for the same method and path throws IllegalStateException.
    var web = new Web();
    web.get("/test", (_, res) -> res.setStatus(200));
    web.get("/test", (_, res) -> res.setStatus(201));
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_emptyMethods_throws() {
    // Use case: route() with an empty method list is rejected with IllegalArgumentException.
    new Web().route(java.util.List.of(), "/test", (_, res) -> res.setStatus(200));
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_emptyParamName_throws() {
    // Use case: A parameter with no name ({}) in the path spec is rejected with IllegalArgumentException.
    new Web().get("/users/{}", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_emptyPath_throws() {
    // Use case: An empty path spec is rejected with IllegalArgumentException.
    new Web().get("", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_methodWithDigits_throws() {
    // Use case: A method name containing a digit (GET1) is rejected with IllegalArgumentException.
    new Web().route(java.util.List.of("GET1"), "/test", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_methodWithInvalidChar_throws() {
    // Use case: A method name containing punctuation (GET!) is rejected with IllegalArgumentException.
    new Web().route(java.util.List.of("GET!"), "/test", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_methodWithWhitespace_throws() {
    // Use case: A method name with a space inside it (GE T) is rejected with IllegalArgumentException.
    new Web().route(java.util.List.of("GE T"), "/test", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_mixedLiteralAndParam_throws() {
    // Use case: A segment must be entirely literal or entirely a parameter. Mixing the two in one segment (foo{id}) is
    // rejected with IllegalArgumentException.
    new Web().get("/users/foo{id}", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_noLeadingSlash_throws() {
    // Use case: A path spec that does not start with a slash (users) is rejected with IllegalArgumentException.
    new Web().get("users", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_nullMethodEntry_throws() {
    // Use case: A method list containing a null entry is rejected with IllegalArgumentException rather than a
    // NullPointerException.
    var list = new java.util.ArrayList<String>();
    list.add(null);
    new Web().route(list, "/test", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_paramNameStartsWithDigit_throws() {
    // Use case: Parameter names follow Java identifier rules, so a name starting with a digit ({1abc}) is rejected with
    // IllegalArgumentException.
    new Web().get("/users/{1abc}", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_paramNameWithHyphen_throws() {
    // Use case: Parameter names follow Java identifier rules, so a name containing a hyphen ({my-id}) is rejected with
    // IllegalArgumentException.
    new Web().get("/users/{my-id}", (_, _) -> {
    });
  }

  // -------------------------------------------------------------------------
  // Method validation
  // -------------------------------------------------------------------------

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_paramNameWithSpace_throws() {
    // Use case: A parameter name padded with spaces ({ id }) is rejected with IllegalArgumentException. The name is not
    // trimmed.
    new Web().get("/users/{ id }", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_pathWithControlChar_throws() {
    // Use case: A literal segment containing a control character (a tab) is rejected with IllegalArgumentException.
    new Web().get("/hello\tworld", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_pathWithSpace_throws() {
    // Use case: A literal segment containing an unencoded space is rejected with IllegalArgumentException.
    new Web().get("/hello world", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_percentInPathSpec_throws() {
    // Use case: The PathParser rejects '%' in pathSpec (our allowed char set is RFC 3986 pchar minus '%'), so a
    // percent-encoded path spec throws IllegalArgumentException.
    new Web().get("/emoji/%F0%9F%98%80", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_unclosedParam_throws() {
    // Use case: A parameter that is opened but never closed ({id) is rejected with IllegalArgumentException.
    new Web().get("/users/{id", (_, _) -> {
    });
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void route_unopenedParam_throws() {
    // Use case: A closing brace with no opening brace (id}) is rejected with IllegalArgumentException.
    new Web().get("/users/id}", (_, _) -> {
    });
  }
}
