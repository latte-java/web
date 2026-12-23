/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc;

/**
 * Revokes the refresh token supplied by the browser at logout.
 *
 * @author Daniel DeGroff
 */
@FunctionalInterface
public interface RefreshTokenRevoker {
  /**
   * Revokes a refresh token. Set timeouts on network calls since logout waits for this method to return.
   *
   * @param refreshToken The nonblank, unverified refresh token read from the logout request.
   * @throws Exception If revocation fails. Logout still proceeds.
   */
  void revoke(String refreshToken) throws Exception;
}
