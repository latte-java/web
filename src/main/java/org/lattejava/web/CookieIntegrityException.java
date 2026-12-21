/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web;

/**
 * Thrown when an encrypted cookie cannot be authenticated, either because its wire format is not valid
 * Base64URL-encoded AES-GCM ciphertext or because the GCM tag fails to verify under every configured key. The latter is
 * indistinguishable from tampering; treat both as "this cookie is no good, clear it."
 *
 * @author Brian Pontarelli
 */
public class CookieIntegrityException extends RuntimeException {
  /**
   * The name of the cookie.
   */
  private final String name;
  /**
   * Why the cookie failed the check.
   */
  private final Reason reason;

  /**
   * Creates an exception with no cause.
   *
   * @param name   The name of the cookie.
   * @param reason Why the cookie failed the check.
   */
  public CookieIntegrityException(String name, Reason reason) {
    this(name, reason, null);
  }

  /**
   * Creates an exception with a cause.
   *
   * @param name   The name of the cookie.
   * @param reason Why the cookie failed the check.
   * @param cause  The cause.
   */
  public CookieIntegrityException(String name, Reason reason, Throwable cause) {
    super("Cookie [" + name + "] failed integrity check [" + reason + "]", cause);
    this.name = name;
    this.reason = reason;
  }

  /**
   * Returns the name of the cookie.
   *
   * @return The cookie name.
   */
  public String name() {
    return name;
  }

  /**
   * Returns why the cookie failed the check.
   *
   * @return The reason.
   */
  public Reason reason() {
    return reason;
  }

  /**
   * The ways a cookie can fail the check.
   */
  public enum Reason {
    /**
     * The GCM tag did not verify under any configured key.
     */
    DECRYPT_FAILED,
    /**
     * The value is not valid Base64URL-encoded AES-GCM ciphertext.
     */
    MALFORMED
  }
}
