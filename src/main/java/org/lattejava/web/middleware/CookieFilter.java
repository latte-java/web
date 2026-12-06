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
 * request. An allow list keeps only the cookies the app uses:
 * <pre>{@code
 * web.install(CookieFilter.allow("access_token", "id_token", "refresh_token", "oidc_state", "oidc_return_to", "flash"));
 * }</pre>
 * An allow list has to name every cookie the app and its middleware read. Leaving out the OIDC state cookie, for
 * example, makes every login fail on a state mismatch. Install the filter before the middleware that reads cookies.
 * <p>
 * A deny list removes named cookies and keeps everything else, for an app that can't list every cookie it uses:
 * <pre>{@code
 * web.install(CookieFilter.deny("_ga", "_ga_*", "_gcl_*", "_fbp"));
 * }</pre>
 * Prefer the allow list where you can. A deny list only covers the cookies someone thought of, while an allow list also
 * covers the next tag added to the site.
 * <p>
 * A pattern is an exact cookie name, or a prefix followed by a single trailing {@code *}. Cookie names are compared
 * case-sensitively. Browsers send only a name and value for each cookie, never its domain, path or other attributes,
 * so names are all a filter can match on. A cookie sent without a name is removed by an allow list and kept by a deny
 * list.
 * <p>
 * This is housekeeping and not a defense against another host on the domain setting a cookie with one of the app's own
 * names. Use a {@code __Host-} cookie name for that.
 *
 * @author Daniel DeGroff
 */
public final class CookieFilter implements Middleware {
  private final boolean allow;
  private final Set<String> names = new HashSet<>();
  private final List<String> prefixes = new ArrayList<>();

  private CookieFilter(boolean allow, String... patterns) {
    this.allow = allow;

    for (String pattern : patterns) {
      if (pattern == null || pattern.isEmpty()) {
        throw new IllegalArgumentException("Cookie name patterns must not be null or empty");
      }

      int star = pattern.indexOf('*');
      if (star == -1) {
        names.add(pattern);
      } else if (star == pattern.length() - 1) {
        prefixes.add(pattern.substring(0, star));
      } else {
        throw new IllegalArgumentException("A cookie name pattern may only have [*] at the end: [" + pattern + "]");
      }
    }
  }

  /**
   * Keeps only cookies whose names match one of the patterns. With no patterns, every cookie is removed.
   *
   * @param patterns Exact names, or prefixes ending in {@code *}.
   * @return The filter.
   */
  public static CookieFilter allow(String... patterns) {
    return new CookieFilter(true, patterns);
  }

  /**
   * Removes cookies whose names match one of the patterns and keeps every other cookie.
   *
   * @param patterns Exact names, or prefixes ending in {@code *}.
   * @return The filter.
   */
  public static CookieFilter deny(String... patterns) {
    return new CookieFilter(false, patterns);
  }

  @Override
  public void handle(HTTPRequest req, HTTPResponse res, MiddlewareChain chain) throws Exception {
    List<String> headers = req.getHeaders(HTTPValues.Headers.Cookie);
    if (headers != null && !headers.isEmpty()) {
      filter(req, headers);
    }

    chain.next(req, res);
  }

  // Works on the raw header so that every cookie-pair the client sent is checked and the kept ones pass through exactly
  // as sent.
  private void filter(HTTPRequest req, List<String> headers) {
    StringJoiner kept = new StringJoiner("; ");
    boolean removed = false;
    for (String header : headers) {
      for (String pair : header.split(";")) {
        pair = pair.strip();
        if (pair.isEmpty()) {
          continue;
        }

        int equals = pair.indexOf('=');
        String name = equals == -1 ? "" : pair.substring(0, equals).strip();
        if (matches(name) == allow) {
          kept.add(pair);
        } else {
          removed = true;
        }
      }
    }

    if (!removed) {
      return;
    }

    // Changing the Cookie header doesn't drop the cookies already parsed from it, so drop them here first. Setting the
    // header then parses the kept cookies again.
    // TODO: Remove the deleteCookie line once web depends on an http release that includes
    //  https://github.com/latte-java/http/pull/5. From then on, setting or removing the header replaces the cookies.
    req.getCookies().forEach(cookie -> req.deleteCookie(cookie.name));
    if (kept.length() == 0) {
      req.removeHeader(HTTPValues.Headers.Cookie);
    } else {
      req.setHeader(HTTPValues.Headers.Cookie, kept.toString());
    }
  }

  private boolean matches(String name) {
    if (names.contains(name)) {
      return true;
    }

    for (String prefix : prefixes) {
      if (name.startsWith(prefix)) {
        return true;
      }
    }

    return false;
  }
}
