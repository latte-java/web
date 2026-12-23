/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc;

import module java.base;

import org.lattejava.web.oidc.internal.OAuthTokenRevoker;

/**
 * Revokes the refresh token supplied by the browser at logout.
 */
@FunctionalInterface
public interface RefreshTokenRevoker {
  /**
   * Creates an OAuth token revoker (RFC 7009). Confidential clients use HTTP Basic authentication. Public clients
   * send their client ID in the form body. The client never follows redirects.
   *
   * @param config The client configuration used for login.
   * @param endpoint The trusted HTTPS revocation endpoint. Loopback HTTP is allowed for local development.
   * @return The revoker.
   */
  static RefreshTokenRevoker oauth(OIDCConfig config, URI endpoint) {
    return new OAuthTokenRevoker(config, endpoint);
  }

  /**
   * Revokes a refresh token. Set timeouts on network calls since logout waits for this method to return.
   *
   * @param refreshToken The nonblank, unverified refresh token read from the logout request.
   * @throws Exception If revocation fails. Logout still proceeds.
   */
  void revoke(String refreshToken) throws Exception;
}
