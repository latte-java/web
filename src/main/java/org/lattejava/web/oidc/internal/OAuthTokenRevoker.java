/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc.internal;

import module java.base;
import module java.net.http;
import module org.lattejava.web;

/**
 * Sends an RFC 7009 token revocation request.
 */
public final class OAuthTokenRevoker implements RefreshTokenRevoker {
  // The shared OIDC client follows redirects, which could forward credentials to another server.
  private static final HttpClient HTTP = HttpClient.newBuilder()
                                                  .connectTimeout(Duration.ofSeconds(5))
                                                  .followRedirects(HttpClient.Redirect.NEVER)
                                                  .build();
  private final OIDCConfig config;
  private final URI endpoint;

  public OAuthTokenRevoker(OIDCConfig config, URI endpoint) {
    this.config = Objects.requireNonNull(config, "config");
    if (endpoint == null || endpoint.getHost() == null || endpoint.getUserInfo() != null || endpoint.getFragment() != null) {
      throw new IllegalArgumentException("The revocation endpoint must be a URL without user information or a fragment");
    }

    Tools.requireSecureURI("revocationEndpoint", endpoint);
    this.endpoint = endpoint;
  }

  @Override
  public void revoke(String refreshToken) throws IOException, InterruptedException {
    var form = new LinkedHashMap<String, String>();
    form.put("token", refreshToken);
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
    var response = HTTP.send(request.build(), HttpResponse.BodyHandlers.discarding());
    if (response.statusCode() != 200) {
      throw new IOException("Refresh token revocation failed with status [" + response.statusCode() + "]");
    }
  }
}
