/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc;

/**
 * Revokes the session's refresh token at the provider when the browser logs out.
 *
 * @author Daniel DeGroff
 */
@FunctionalInterface
public interface RefreshTokenRevoker {
  /**
   * Revokes the refresh token for the tokens read from the logout request. The tokens are unverified and any of them
   * can be {@code null}, so verify a token before trusting its claims. Set timeouts on network calls since logout
   * waits for this method to return.
   *
   * @param tokens The unverified tokens read from the logout request.
   * @throws Exception If revocation fails. Logout still proceeds.
   */
  void revoke(Tokens tokens) throws Exception;
}
