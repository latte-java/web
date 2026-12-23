/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc;

import module java.base;
import module java.net.http;

import org.lattejava.web.oidc.internal.Tools;

/**
 * Revokes a refresh token when browser logout starts. Use {@link #rfc7009(OIDCConfig, URI)} for OAuth token revocation
 * or supply a provider-specific implementation. Logout does not authenticate the tokens. Verify any claims used to
 * identify a session before acting on them, especially when using a privileged provider API.
 */
@FunctionalInterface
public interface RefreshTokenRevoker {
  /**
   * Creates an RFC 7009 revoker. Confidential clients use HTTP Basic authentication. Public clients send their client
   * ID in the form body. The endpoint must be a trusted provider URL supplied by the application.
   *
   * @param config The client configuration.
   * @param endpoint The HTTPS revocation endpoint.
   * @return The revoker.
   */
  static RefreshTokenRevoker rfc7009(OIDCConfig config, URI endpoint) {
    return rfc7009(config, endpoint, Tools.RevocationClient.HTTP);
  }

  /**
   * Creates an RFC 7009 revoker with an application-managed client, for example to configure a private trust store.
   *
   * @param config The client configuration.
   * @param endpoint The HTTPS revocation endpoint.
   * @param client An HTTP client that never follows redirects.
   * @return The revoker.
   */
  static RefreshTokenRevoker rfc7009(OIDCConfig config, URI endpoint, HttpClient client) {
    Objects.requireNonNull(config);
    if (endpoint == null || !"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null ||
        endpoint.getUserInfo() != null || endpoint.getFragment() != null) {
      throw new IllegalArgumentException("The revocation endpoint must be an HTTPS URL without user information or a fragment");
    }
    if (client.followRedirects() != HttpClient.Redirect.NEVER) {
      throw new IllegalArgumentException("The revocation client must not follow redirects");
    }

    return tokens -> {
      var form = new LinkedHashMap<String, String>();
      form.put("token", tokens.refreshToken());
      form.put("token_type_hint", "refresh_token");
      var request = HttpRequest.newBuilder(endpoint)
                               .timeout(Tools.REQUEST_TIMEOUT)
                               .header("Content-Type", "application/x-www-form-urlencoded");
      if (config.publicClient()) {
        form.put("client_id", config.clientId());
      } else {
        String clientID = URLEncoder.encode(config.clientId(), StandardCharsets.UTF_8);
        String credentials = clientID + ":" + URLEncoder.encode(config.clientSecret(), StandardCharsets.UTF_8);
        request.header("Authorization", "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8)));
      }

      request.POST(HttpRequest.BodyPublishers.ofString(Tools.formEncode(form)));
      var response = client.send(request.build(), HttpResponse.BodyHandlers.discarding());
      if (response.statusCode() != 200) {
        throw new IOException("Refresh token revocation failed with status [" + response.statusCode() + "]");
      }
    };
  }

  /**
   * Revokes the supplied refresh token. Bound network calls since logout waits for this method to return.
   *
   * @param tokens The unverified tokens read from the logout request. Only the refresh token is guaranteed present.
   * @throws Exception If revocation fails. Logout still proceeds.
   */
  void revoke(Tokens tokens) throws Exception;
}
