/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.middleware;

import module java.base;
import module org.lattejava.http;
import module org.lattejava.web;

/**
 * A middleware that removes unwanted cookies from the request before anything downstream sees them. Removed cookies are
 * gone from {@link HTTPRequest#getCookies()} and from the raw {@code Cookie} header, so they can't reach handlers,
 * logs or request dumps.
 * <p>
 * The typical use is an app on a subdomain of a marketing site. Analytics and advertising scripts on the site set
 * cookies for the whole domain ({@code _ga}, {@code _fbp} and the like), and the browser sends them to the app on every
 * request. An allow list keeps only the cookies the app writes:
 * <pre>{@code
 * web.install(CookieFilter.allow("__Host-access_token", "__Host-refresh_token", "__Host-oidc_*"));
 * }</pre>
 * A deny list removes named cookies and keeps everything else, for an app that can't list every cookie it uses:
 * <pre>{@code
 * web.install(CookieFilter.deny("_ga", "_ga_*", "_gcl_*", "_fbp"));
 * }</pre>
 * Prefer the allow list where you can. A deny list only covers the cookies someone thought of, while an allow list also
 * covers the next tag added to the site.
 * <p>
 * A pattern is an exact cookie name, or a prefix followed by a single trailing {@code *}. Cookie names are compared
 * case-sensitively. Browsers send only a name and value for each cookie, never its domain, path or other attributes,
 * so names are what a filter can match on. For anything else, such as a value-size limit, use
 * {@link #of(Predicate)}.
 *
 * @author Daniel DeGroff
 */
public final class CookieFilter implements Middleware {
  private final Predicate<Cookie> keep;

  private CookieFilter(Predicate<Cookie> keep) {
    this.keep = keep;
  }

  /**
   * Keeps only cookies whose names match one of the patterns. With no patterns, every cookie is removed.
   *
   * @param patterns Exact names, or prefixes ending in {@code *}.
   * @return The filter.
   */
  public static CookieFilter allow(String... patterns) {
    return allow(Arrays.asList(patterns));
  }

  /**
   * Keeps only cookies whose names match one of the patterns. With no patterns, every cookie is removed.
   *
   * @param patterns Exact names, or prefixes ending in {@code *}.
   * @return The filter.
   */
  public static CookieFilter allow(Collection<String> patterns) {
    Predicate<String> matches = matcher(patterns);
    return new CookieFilter(c -> matches.test(c.name));
  }

  /**
   * Removes cookies whose names match one of the patterns and keeps every other cookie.
   *
   * @param patterns Exact names, or prefixes ending in {@code *}.
   * @return The filter.
   */
  public static CookieFilter deny(String... patterns) {
    return deny(Arrays.asList(patterns));
  }

  /**
   * Removes cookies whose names match one of the patterns and keeps every other cookie.
   *
   * @param patterns Exact names, or prefixes ending in {@code *}.
   * @return The filter.
   */
  public static CookieFilter deny(Collection<String> patterns) {
    Predicate<String> matches = matcher(patterns);
    return new CookieFilter(c -> !matches.test(c.name));
  }

  /**
   * Keeps the cookies the predicate accepts. The predicate sees each cookie's name and value; request cookies carry no
   * other attributes.
   *
   * @param keep Returns {@code true} for a cookie to keep.
   * @return The filter.
   */
  public static CookieFilter of(Predicate<Cookie> keep) {
    Objects.requireNonNull(keep, "keep");
    return new CookieFilter(keep);
  }

  private static Predicate<String> matcher(Collection<String> patterns) {
    Set<String> exact = new HashSet<>();
    List<String> prefixes = new ArrayList<>();
    for (String pattern : patterns) {
      if (pattern == null || pattern.isEmpty()) {
        throw new IllegalArgumentException("Cookie name patterns must not be null or empty");
      }

      int star = pattern.indexOf('*');
      if (star == -1) {
        exact.add(pattern);
      } else if (star == pattern.length() - 1) {
        prefixes.add(pattern.substring(0, star));
      } else {
        throw new IllegalArgumentException("A cookie name pattern may only have [*] at the end: [" + pattern + "]");
      }
    }

    List<String> prefixList = List.copyOf(prefixes);
    return name -> {
      if (exact.contains(name)) {
        return true;
      }

      for (String prefix : prefixList) {
        if (name.startsWith(prefix)) {
          return true;
        }
      }

      return false;
    };
  }

  @Override
  public void handle(HTTPRequest req, HTTPResponse res, MiddlewareChain chain) throws Exception {
    List<String> headers = req.getHeaders(HTTPValues.Headers.Cookie);
    if (headers != null && !headers.isEmpty()) {
      filter(req, headers);
    }

    chain.next(req, res);
  }

  // Works from the raw header rather than getCookies(), which holds one cookie per name, so that every cookie the
  // browser sent is checked, including repeated names.
  private void filter(HTTPRequest req, List<String> headers) {
    List<Cookie> kept = new ArrayList<>();
    Set<String> removed = new HashSet<>();
    for (String header : headers) {
      for (Cookie cookie : Cookie.fromRequestHeader(header)) {
        if (keep.test(cookie)) {
          kept.add(cookie);
        } else {
          removed.add(cookie.name);
        }
      }
    }

    if (removed.isEmpty()) {
      return;
    }

    removed.forEach(req::deleteCookie);
    if (kept.isEmpty()) {
      req.removeHeader(HTTPValues.Headers.Cookie);
      return;
    }

    // Setting the header parses it again, which puts back any kept cookie that shares a name with a removed one.
    StringJoiner joiner = new StringJoiner("; ");
    kept.forEach(c -> joiner.add(c.name + "=" + c.value));
    req.setHeader(HTTPValues.Headers.Cookie, joiner.toString());
  }
}
