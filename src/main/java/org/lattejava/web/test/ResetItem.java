/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.test;

/**
 * Items that {@link WebTestAsserter#reset(ResetItem...)} can clear between requests.
 *
 * @author Brian Pontarelli
 */
public enum ResetItem {
  /**
   * Clears the cookie jar.
   */
  Cookies,
  /**
   * Replaces the HTTP client with a new one.
   */
  HttpClient,
  /**
   * Clears the request state: the body, form fields, headers and URL parameters.
   */
  Request
}
