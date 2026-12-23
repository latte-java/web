/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.oidc;

import module java.base;
import module org.lattejava.http;

import org.lattejava.web.*;
import org.lattejava.web.oidc.internal.*;

/**
 * Per-browser-profile settings: the session-flow paths, cookie names, redirect targets, and challenge handlers, plus
 * the token transport. Token transport is entirely the concern of the {@link TokenReader} and {@link TokenWriter},
 * which default to cookies. All fields have sensible defaults; override via {@link #builder()}.
 *
 * @param authorizationParameters Additional authorization parameters computed for each login.
 * @param tokenReader        Reads the tokens from a request.
 * @param tokenWriter        Writes the tokens to a response.
 * @param stateCookieName    The name of the cookie that holds the state and PKCE code verifier during login.
 * @param returnToCookieName The name of the cookie that holds the URL to return to after login.
 * @param loginPath          The path that starts a login.
 * @param callbackPath       The path the IdP redirects to after a login.
 * @param logoutPath         The path that starts a logout.
 * @param logoutReturnPath   The path the IdP redirects to after a logout.
 * @param postLoginPage      The page shown after a login when there is no safe URL to return to.
 * @param postLogoutPage     The page shown after a logout.
 * @param errorPage          The page shown when a login fails.
 * @param forbiddenHandler   Handles a request that is denied because the user lacks a required role.
 * @param unavailableHandler Handles a request that cannot be authenticated because the IdP is unreachable.
 * @author Brian Pontarelli
 */
public record BrowserSettings(
    Function<HTTPRequest, Map<String, String>> authorizationParameters,
    TokenReader tokenReader,
    TokenWriter tokenWriter,
    String stateCookieName,
    String returnToCookieName,
    String loginPath,
    String callbackPath,
    String logoutPath,
    String logoutReturnPath,
    String postLoginPage,
    String postLogoutPage,
    String errorPage,
    Handler forbiddenHandler,
    Handler unavailableHandler
) {
  /**
   * Creates a builder.
   *
   * @return A new Builder pre-populated with sensible defaults.
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * A builder for {@link BrowserSettings}. The token transport defaults to a {@link CookieTokenReader} /
   * {@link CookieTokenWriter} pair using the token cookie names ({@code access_token}, {@code refresh_token},
   * {@code id_token} unless set) and a 30-day refresh-cookie max age. To replace the transport entirely, supply a
   * {@link #tokenReader(TokenReader)} / {@link #tokenWriter(TokenWriter)}; the token cookie names are then unused.
   * <p>
   * Any of the cookie names may carry the {@code __Host-} prefix, so that no other host on the domain can set or
   * shadow them. The cookie writer adds the attributes the prefix requires.
   * <p>
   * The id token cookie is readable by scripts, so its name can't carry the {@code __Http-} or {@code __Host-Http-}
   * prefix, which require {@code HttpOnly}. {@link #build()} throws {@link IllegalStateException} for such a name. The
   * access and refresh token cookies are {@code HttpOnly} and may use any prefix.
   */
  public static class Builder {
    private String accessTokenCookieName = CookieTokenWriter.ACCESS_TOKEN_COOKIE;
    private Function<HTTPRequest, Map<String, String>> authorizationParameters = req -> Map.of();
    private String callbackPath = "/oidc/return";
    private String errorPage = "/";
    private Handler forbiddenHandler = Defaults::forbidden;
    private String idTokenCookieName = CookieTokenWriter.ID_TOKEN_COOKIE;
    private String loginPath = "/login";
    private String logoutPath = "/logout";
    private String logoutReturnPath = "/oidc/logout-return";
    private String postLoginPage = "/";
    private String postLogoutPage = "/";
    private String refreshTokenCookieName = CookieTokenWriter.REFRESH_TOKEN_COOKIE;
    private String returnToCookieName = "oidc_return_to";
    private String stateCookieName = "oidc_state";
    private TokenReader tokenReader;
    private TokenWriter tokenWriter;
    private Handler unavailableHandler = Defaults::unavailable;

    /**
     * Creates a builder with the defaults.
     */
    public Builder() {
    }

    /**
     * Returns a new {@link BrowserSettings}, using the default cookie transport for any reader or writer that was not
     * set.
     *
     * @return The settings.
     */
    public BrowserSettings build() {
      // The default writer makes the id token cookie readable by scripts, which the Http prefixes forbid. Failing here
      // beats failing in the callback, after the user has logged in.
      if (tokenWriter == null &&
          (idTokenCookieName.regionMatches(true, 0, "__Http-", 0, 7) || idTokenCookieName.regionMatches(true, 0, "__Host-Http-", 0, 12))) {
        throw new IllegalStateException("The id token cookie [" + idTokenCookieName + "] has a prefix that requires HttpOnly, but the id token cookie is readable by scripts. Use the [__Host-] or [__Secure-] prefix instead");
      }

      TokenReader reader = tokenReader != null
          ? tokenReader
          : new CookieTokenReader(accessTokenCookieName, refreshTokenCookieName, idTokenCookieName);
      TokenWriter writer = tokenWriter != null
          ? tokenWriter
          : new CookieTokenWriter(accessTokenCookieName, refreshTokenCookieName, idTokenCookieName,
              CookieTokenWriter.REFRESH_TOKEN_MAX_AGE);
      return new BrowserSettings(authorizationParameters, reader, writer, stateCookieName, returnToCookieName, loginPath, callbackPath,
          logoutPath, logoutReturnPath, postLoginPage, postLogoutPage, errorPage, forbiddenHandler, unavailableHandler);
    }

    /**
     * Sets the name of the access token cookie. Defaults to {@code access_token}. Unused when a token reader and writer
     * are set.
     *
     * @param value The cookie name.
     * @return This builder.
     */
    public Builder accessTokenCookieName(String value) {
      this.accessTokenCookieName = Objects.requireNonNull(value, "accessTokenCookieName must not be null");
      return this;
    }

    /**
     * Supplies extra parameters for each authorization redirect. Return unencoded names and values, or an empty map
     * to add nothing. Names must be nonblank and cannot duplicate parameters managed by the login flow (including
     * {@code idp_hint}) or already present on the authorization endpoint. Conflicts throw {@link IllegalArgumentException}
     * before the login cookies are written.
     *
     * @param value The function called for each login request.
     * @return This builder.
     */
    public Builder authorizationParameters(Function<HTTPRequest, Map<String, String>> value) {
      this.authorizationParameters = Objects.requireNonNull(value, "authorizationParameters must not be null");
      return this;
    }

    /**
     * Sets the path the IdP redirects to after a login. Defaults to {@code /oidc/return}.
     *
     * @param value The path.
     * @return This builder.
     */
    public Builder callbackPath(String value) {
      this.callbackPath = value;
      return this;
    }

    /**
     * Sets the page shown when a login fails. Defaults to {@code /}. The redirect adds the {@code oidc_error} and
     * {@code oidc_error_description} query parameters.
     *
     * @param value The page.
     * @return This builder.
     */
    public Builder errorPage(String value) {
      this.errorPage = value;
      return this;
    }

    /**
     * Sets the handler for a request that is denied because the user lacks a required role.
     * Defaults to a plain 403 page.
     *
     * @param value The handler.
     * @return This builder.
     */
    public Builder forbiddenHandler(Handler value) {
      this.forbiddenHandler = value;
      return this;
    }

    /**
     * Sets the name of the id token cookie. Defaults to {@code id_token}.
     * Unused when a token reader and writer are set.
     *
     * @param value The cookie name.
     * @return This builder.
     */
    public Builder idTokenCookieName(String value) {
      this.idTokenCookieName = Objects.requireNonNull(value, "idTokenCookieName must not be null");
      return this;
    }

    /**
     * Sets the path that starts a login. Defaults to {@code /login}.
     *
     * @param value The path.
     * @return This builder.
     */
    public Builder loginPath(String value) {
      this.loginPath = value;
      return this;
    }

    /**
     * Sets the path that starts a logout. Defaults to {@code /logout}.
     *
     * @param value The path.
     * @return This builder.
     */
    public Builder logoutPath(String value) {
      this.logoutPath = value;
      return this;
    }

    /**
     * Sets the path the IdP redirects to after a logout. Defaults to {@code /oidc/logout-return}.
     *
     * @param value The path.
     * @return This builder.
     */
    public Builder logoutReturnPath(String value) {
      this.logoutReturnPath = value;
      return this;
    }

    /**
     * Sets the page shown after a login when there is no safe URL to return to. Defaults to {@code /}.
     *
     * @param value The page.
     * @return This builder.
     */
    public Builder postLoginPage(String value) {
      this.postLoginPage = value;
      return this;
    }

    /**
     * Sets the page shown after a logout. Defaults to {@code /}.
     *
     * @param value The page.
     * @return This builder.
     */
    public Builder postLogoutPage(String value) {
      this.postLogoutPage = value;
      return this;
    }

    /**
     * Sets the name of the refresh token cookie. Defaults to {@code refresh_token}. Unused when a token reader and
     * writer are set.
     *
     * @param value The cookie name.
     * @return This builder.
     */
    public Builder refreshTokenCookieName(String value) {
      this.refreshTokenCookieName = Objects.requireNonNull(value, "refreshTokenCookieName must not be null");
      return this;
    }

    /**
     * Sets the name of the cookie that holds the URL to return to after login. Defaults to {@code oidc_return_to}.
     *
     * @param value The cookie name.
     * @return This builder.
     */
    public Builder returnToCookieName(String value) {
      this.returnToCookieName = value;
      return this;
    }

    /**
     * Sets the name of the cookie that holds the state and PKCE code verifier during login. Defaults to
     * {@code oidc_state}.
     *
     * @param value The cookie name.
     * @return This builder.
     */
    public Builder stateCookieName(String value) {
      this.stateCookieName = value;
      return this;
    }

    /**
     * Sets the reader that takes the tokens from a request. Defaults to a cookie reader.
     *
     * @param value The token reader.
     * @return This builder.
     */
    public Builder tokenReader(TokenReader value) {
      this.tokenReader = value;
      return this;
    }

    /**
     * Sets the writer that puts the tokens on a response. Defaults to a cookie writer.
     *
     * @param value The token writer.
     * @return This builder.
     */
    public Builder tokenWriter(TokenWriter value) {
      this.tokenWriter = value;
      return this;
    }

    /**
     * Sets the handler for a request that cannot be authenticated because the IdP is unreachable. Defaults to a plain
     * 503 page.
     *
     * @param value The handler.
     * @return This builder.
     */
    public Builder unavailableHandler(Handler value) {
      this.unavailableHandler = value;
      return this;
    }
  }

  /**
   * Minimal default page handlers for the redirect challenge.
   */
  static final class Defaults {
    private Defaults() {
    }

    static void forbidden(HTTPRequest req, HTTPResponse res) throws Exception {
      res.setStatus(403);
      res.setContentType("text/html; charset=utf-8");
      res.getWriter().write("<!DOCTYPE html><html lang=\"en\"><head><title>Forbidden</title></head>"
          + "<body><h1>403 Forbidden</h1></body></html>");
    }

    static void unavailable(HTTPRequest req, HTTPResponse res) throws Exception {
      res.setStatus(503);
      res.setContentType("text/html; charset=utf-8");
      res.getWriter().write(
          "<!DOCTYPE html><html lang=\"en\"><head><title>Service Unavailable</title></head>"
              + "<body><h1>503 Service Unavailable</h1></body></html>");
    }
  }
}
