/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module org.lattejava.jwt;
import module org.testng;

import org.lattejava.web.oidc.*;

import static org.testng.Assert.*;

/**
 * Unit tests for {@link Authorizer} built-in factories.
 *
 * @author Brian Pontarelli
 */
public class AuthorizerTest {
  private static final Function<JWT, Set<String>> ROLES =
      jwt -> new HashSet<>(jwt.getList("roles", String.class));

  @Test
  public void emptyRolesRejected() {
    // Use case: hasAnyRole and hasAllRoles are each called with a roles function but no role names. Both factories
    // throw IllegalArgumentException instead of building an authorizer with nothing to check.
    assertThrows(IllegalArgumentException.class, () -> Authorizer.hasAnyRole(ROLES));
    assertThrows(IllegalArgumentException.class, () -> Authorizer.hasAllRoles(ROLES));
  }

  @Test
  public void hasAllRoles_allPresent_passes() {
    // Use case: The JWT's roles are user and moderator, and hasAllRoles requires user and moderator. Every required
    // role is present, so authorize returns true.
    JWT jwt = JWT.builder().claim("roles", List.of("user", "moderator")).build();
    assertTrue(Authorizer.hasAllRoles(ROLES, "user", "moderator").authorize(null, jwt));
  }

  @Test
  public void hasAllRoles_missingOne_fails() {
    // Use case: The JWT's roles are user and moderator, and hasAllRoles requires user and admin. The admin role is
    // missing, so authorize returns false.
    JWT jwt = JWT.builder().claim("roles", List.of("user", "moderator")).build();
    assertFalse(Authorizer.hasAllRoles(ROLES, "user", "admin").authorize(null, jwt));
  }

  @Test
  public void hasAnyRole_atLeastOnePresent_passes() {
    // Use case: The JWT's roles are user and moderator, and hasAnyRole accepts admin or moderator. One accepted role is
    // present, so authorize returns true.
    JWT jwt = JWT.builder().claim("roles", List.of("user", "moderator")).build();
    assertTrue(Authorizer.hasAnyRole(ROLES, "admin", "moderator").authorize(null, jwt));
  }

  @Test
  public void hasAnyRole_nonePresent_fails() {
    // Use case: The JWT's roles are user and moderator, and hasAnyRole accepts only admin. None of the accepted roles
    // is present, so authorize returns false.
    JWT jwt = JWT.builder().claim("roles", List.of("user", "moderator")).build();
    assertFalse(Authorizer.hasAnyRole(ROLES, "admin").authorize(null, jwt));
  }
}
