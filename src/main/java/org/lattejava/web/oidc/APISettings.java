/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc;

import module org.lattejava.web;

import org.lattejava.web.oidc.internal.*;

/**
 * Per-API-profile settings: token transport defaults for header-based clients. All fields have sensible defaults;
 * override via {@link #builder()}.
 *
 * @param tokenReader Reads the tokens from a request.
 * @param tokenWriter Writes the tokens to a response.
 * @author Brian Pontarelli
 */
public record APISettings(TokenReader tokenReader, TokenWriter tokenWriter) {
  public static final String AUTHORIZATION = "Authorization";
  public static final String X_ACCESS_TOKEN = "X-Access-Token";
  public static final String X_REFRESH_TOKEN = "X-Refresh-Token";

  /**
   * Creates a builder.
   *
   * @return A new Builder pre-populated with sensible defaults.
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * A builder for {@link APISettings}. Defaults to reading the access token from {@code Authorization: Bearer} and the
   * refresh token from {@code X-Refresh-Token}, and writing refreshed tokens to {@code X-Access-Token} and
   * {@code X-Refresh-Token}.
   */
  public static class Builder {
    private TokenReader tokenReader;
    private TokenWriter tokenWriter;

    /**
     * Creates a builder with the defaults.
     */
    public Builder() {
    }

    /**
     * Returns a new {@link APISettings}, using the default header transport for any reader or writer that was not set.
     *
     * @return The settings.
     */
    public APISettings build() {
      TokenReader reader = tokenReader != null ? tokenReader : new HeaderTokenReader(AUTHORIZATION, X_REFRESH_TOKEN);
      TokenWriter writer = tokenWriter != null ? tokenWriter : new HeaderTokenWriter(X_ACCESS_TOKEN, X_REFRESH_TOKEN);
      return new APISettings(reader, writer);
    }

    /**
     * Sets the reader that takes the tokens from a request. Defaults to a header reader.
     *
     * @param value The token reader.
     * @return This builder.
     */
    public Builder tokenReader(TokenReader value) {
      this.tokenReader = value;
      return this;
    }

    /**
     * Sets the writer that puts the tokens on a response. Defaults to a header writer.
     *
     * @param value The token writer.
     * @return This builder.
     */
    public Builder tokenWriter(TokenWriter value) {
      this.tokenWriter = value;
      return this;
    }
  }
}
