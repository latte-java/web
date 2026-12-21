/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.middleware;

import module java.base;

/**
 * A fluent builder for {@code Content-Security-Policy} header values. Pair with
 * {@link SecurityHeaders#contentSecurityPolicy(CSP)} to plug the result into the security-headers middleware.
 *
 * @author Brian Pontarelli
 */
@SuppressWarnings("unused")
public class CSP {
  /**
   * The source expression that allows inline speculation rules.
   */
  public static final String INLINE_SPECULATION_RULES = "'inline-speculation-rules'";
  /**
   * The source expression that allows no sources.
   */
  public static final String NONE = "'none'";
  /**
   * The source expression that adds a sample of the violating code to violation reports.
   */
  public static final String REPORT_SAMPLE = "'report-sample'";
  /**
   * The source expression for the page's own origin.
   */
  public static final String SELF = "'self'";
  /**
   * The source expression that extends trust from a script allowed by a nonce or hash to the scripts it loads.
   */
  public static final String STRICT_DYNAMIC = "'strict-dynamic'";
  /**
   * The source expression that allows {@code eval} and similar string-to-code calls.
   */
  public static final String UNSAFE_EVAL = "'unsafe-eval'";
  /**
   * The source expression that allows inline event handlers and style attributes that match a hash.
   */
  public static final String UNSAFE_HASHES = "'unsafe-hashes'";
  /**
   * The source expression that allows inline scripts and styles.
   */
  public static final String UNSAFE_INLINE = "'unsafe-inline'";
  /**
   * The source expression that allows WebAssembly compilation without allowing {@code eval}.
   */
  public static final String WASM_UNSAFE_EVAL = "'wasm-unsafe-eval'";
  private static final Pattern DIRECTIVE_NAME = Pattern.compile("[a-z][a-z0-9-]*");
  private final Map<String, List<String>> directives = new LinkedHashMap<>();

  private CSP() {
  }

  /**
   * Creates a builder that holds the default policy.
   *
   * @return A new CSP builder pre-populated to match the default policy that {@link SecurityHeaders} emits. Each call
   *     returns a fresh instance; mutating it does not affect other callers.
   */
  public static CSP defaults() {
    return new CSP()
        .defaultSrc(SELF)
        .styleSrc(SELF, "https://fonts.googleapis.com")
        .fontSrc(SELF, "https://fonts.gstatic.com")
        .imgSrc(SELF)
        .objectSrc(NONE)
        .baseUri(SELF)
        .frameAncestors(NONE)
        .formAction(SELF)
        .upgradeInsecureRequests();
  }

  /**
   * Creates a builder with no directives.
   *
   * @return A new empty CSP builder. Building it returns the empty string.
   */
  public static CSP empty() {
    return new CSP();
  }

  /**
   * Builds a nonce source expression.
   *
   * @param value The nonce value (the random per-response token).
   * @return The source expression for the nonce, e.g. {@code 'nonce-abc123'}.
   * @throws IllegalArgumentException if {@code value} is null or empty.
   */
  public static String nonce(String value) {
    requireNonEmpty(value, "nonce value");
    return "'nonce-" + value + "'";
  }

  /**
   * Builds a SHA-256 hash source expression.
   *
   * @param base64Digest The base64-encoded SHA-256 digest of the inline block's bytes.
   * @return The source expression for the hash, e.g. {@code 'sha256-aZkLp='}.
   * @throws IllegalArgumentException if {@code base64Digest} is null or empty.
   */
  public static String sha256(String base64Digest) {
    requireNonEmpty(base64Digest, "sha256 digest");
    return "'sha256-" + base64Digest + "'";
  }

  /**
   * Builds a SHA-384 hash source expression.
   *
   * @param base64Digest The base64-encoded SHA-384 digest of the inline block's bytes.
   * @return The source expression for the hash, e.g. {@code 'sha384-aZkLp='}.
   * @throws IllegalArgumentException if {@code base64Digest} is null or empty.
   */
  public static String sha384(String base64Digest) {
    requireNonEmpty(base64Digest, "sha384 digest");
    return "'sha384-" + base64Digest + "'";
  }

  /**
   * Builds a SHA-512 hash source expression.
   *
   * @param base64Digest The base64-encoded SHA-512 digest of the inline block's bytes.
   * @return The source expression for the hash, e.g. {@code 'sha512-aZkLp='}.
   * @throws IllegalArgumentException if {@code base64Digest} is null or empty.
   */
  public static String sha512(String base64Digest) {
    requireNonEmpty(base64Digest, "sha512 digest");
    return "'sha512-" + base64Digest + "'";
  }

  private static void requireNonEmpty(String value, String label) {
    if (value == null || value.isEmpty()) {
      throw new IllegalArgumentException("CSP " + label + " must be non-null and non-empty: [" + value + "]");
    }
  }

  private static void validateDirectiveName(String name) {
    if (name == null || !DIRECTIVE_NAME.matcher(name).matches()) {
      throw new IllegalArgumentException("CSP directive name is invalid: [" + name + "]");
    }
  }

  private static void validateValue(String value) {
    if (value == null || value.isEmpty()) {
      throw new IllegalArgumentException("CSP source value must be non-empty: [" + value + "]");
    }

    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      if (c == ';' || Character.isWhitespace(c)) {
        throw new IllegalArgumentException("CSP source value must not contain [;] or whitespace: [" + value + "]");
      }
    }
  }

  /**
   * Appends source values to the {@code base-uri} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addBaseUri(String... sources) {
    return addDirective("base-uri", sources);
  }

  /**
   * Appends source values to the {@code child-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addChildSrc(String... sources) {
    return addDirective("child-src", sources);
  }

  /**
   * Appends source values to the {@code connect-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addConnectSrc(String... sources) {
    return addDirective("connect-src", sources);
  }

  /**
   * Appends source values to the {@code default-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addDefaultSrc(String... sources) {
    return addDirective("default-src", sources);
  }

  /**
   * Appends source values to the named directive. Creates the directive if absent. Values already present in the
   * directive are not added again (case-sensitive).
   *
   * @param name   The directive name.
   * @param values The source values to append.
   * @return This builder.
   * @throws IllegalArgumentException if {@code name} is not a valid directive name, or a value is null, empty, or
   *                                  contains {@code ;} or whitespace.
   */
  public CSP addDirective(String name, String... values) {
    validateDirectiveName(name);
    for (String v : values) {
      validateValue(v);
    }

    List<String> list = directives.computeIfAbsent(name, _ -> new ArrayList<>());
    for (String v : values) {
      if (!list.contains(v)) {
        list.add(v);
      }
    }

    return this;
  }

  /**
   * Appends source values to the {@code font-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addFontSrc(String... sources) {
    return addDirective("font-src", sources);
  }

  /**
   * Appends source values to the {@code form-action} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addFormAction(String... sources) {
    return addDirective("form-action", sources);
  }

  /**
   * Appends source values to the {@code frame-ancestors} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addFrameAncestors(String... sources) {
    return addDirective("frame-ancestors", sources);
  }

  /**
   * Appends source values to the {@code frame-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addFrameSrc(String... sources) {
    return addDirective("frame-src", sources);
  }

  /**
   * Appends source values to the {@code img-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addImgSrc(String... sources) {
    return addDirective("img-src", sources);
  }

  /**
   * Appends source values to the {@code manifest-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addManifestSrc(String... sources) {
    return addDirective("manifest-src", sources);
  }

  /**
   * Appends source values to the {@code media-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addMediaSrc(String... sources) {
    return addDirective("media-src", sources);
  }

  /**
   * Appends source values to the {@code object-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addObjectSrc(String... sources) {
    return addDirective("object-src", sources);
  }

  /**
   * Appends sandbox tokens to the {@code sandbox} directive. See {@link #addDirective(String, String...)}.
   *
   * @param tokens The sandbox tokens to append.
   * @return This builder.
   */
  public CSP addSandbox(String... tokens) {
    return addDirective("sandbox", tokens);
  }

  /**
   * Appends source values to the {@code script-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addScriptSrc(String... sources) {
    return addDirective("script-src", sources);
  }

  /**
   * Appends source values to the {@code style-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addStyleSrc(String... sources) {
    return addDirective("style-src", sources);
  }

  /**
   * Appends source values to the {@code worker-src} directive. See {@link #addDirective(String, String...)}.
   *
   * @param sources The source values to append.
   * @return This builder.
   */
  public CSP addWorkerSrc(String... sources) {
    return addDirective("worker-src", sources);
  }

  /**
   * Replaces the {@code base-uri} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP baseUri(String... sources) {
    return directive("base-uri", sources);
  }

  /**
   * Renders the policy.
   *
   * @return The CSP header value rendered from the current directives, in insertion order. Returns the empty string
   *     when no directives are present.
   */
  public String build() {
    if (directives.isEmpty()) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    boolean first = true;
    for (Map.Entry<String, List<String>> e : directives.entrySet()) {
      if (!first) {
        sb.append("; ");
      }
      sb.append(e.getKey());
      for (String v : e.getValue()) {
        sb.append(' ').append(v);
      }
      first = false;
    }
    return sb.toString();
  }

  /**
   * Replaces the {@code child-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP childSrc(String... sources) {
    return directive("child-src", sources);
  }

  /**
   * Replaces the {@code connect-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP connectSrc(String... sources) {
    return directive("connect-src", sources);
  }

  /**
   * Replaces the {@code default-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP defaultSrc(String... sources) {
    return directive("default-src", sources);
  }

  /**
   * Replaces the named directive with the given source values. If {@code values} is empty, the directive becomes a flag
   * directive (rendered as just its name, e.g. {@code upgrade-insecure-requests}).
   *
   * @param name   The directive name (e.g. {@code script-src}).
   * @param values The source values to set (e.g. {@code 'self'}, {@code https://example.com}). Pass none for a flag
   *               directive.
   * @return This builder.
   * @throws IllegalArgumentException if {@code name} is not a valid directive name, or a value is null, empty, or
   *                                  contains {@code ;} or whitespace.
   */
  public CSP directive(String name, String... values) {
    validateDirectiveName(name);
    for (String v : values) {
      validateValue(v);
    }

    List<String> list = new ArrayList<>(Arrays.asList(values));
    directives.put(name, list);
    return this;
  }

  /**
   * Replaces the {@code font-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP fontSrc(String... sources) {
    return directive("font-src", sources);
  }

  /**
   * Replaces the {@code form-action} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP formAction(String... sources) {
    return directive("form-action", sources);
  }

  /**
   * Replaces the {@code frame-ancestors} directive with the given source values.
   * See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP frameAncestors(String... sources) {
    return directive("frame-ancestors", sources);
  }

  /**
   * Replaces the {@code frame-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP frameSrc(String... sources) {
    return directive("frame-src", sources);
  }

  /**
   * Replaces the {@code img-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP imgSrc(String... sources) {
    return directive("img-src", sources);
  }

  /**
   * Replaces the {@code manifest-src} directive with the given source values.
   * See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP manifestSrc(String... sources) {
    return directive("manifest-src", sources);
  }

  /**
   * Replaces the {@code media-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP mediaSrc(String... sources) {
    return directive("media-src", sources);
  }

  /**
   * Replaces the {@code object-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP objectSrc(String... sources) {
    return directive("object-src", sources);
  }

  /**
   * Removes the named directive from the policy. No-op if the directive is not present.
   *
   * @param name The directive name.
   * @return This builder.
   */
  public CSP remove(String name) {
    directives.remove(name);
    return this;
  }

  /**
   * Removes source values from the {@code base-uri} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeBaseUri(String... sources) {
    return removeDirective("base-uri", sources);
  }

  /**
   * Removes source values from the {@code child-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeChildSrc(String... sources) {
    return removeDirective("child-src", sources);
  }

  /**
   * Removes source values from the {@code connect-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeConnectSrc(String... sources) {
    return removeDirective("connect-src", sources);
  }

  /**
   * Removes source values from the {@code default-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeDefaultSrc(String... sources) {
    return removeDirective("default-src", sources);
  }

  /**
   * Removes the given source values from the named directive, dropping the directive if it becomes empty. Values that
   * are not present are skipped. Flag directives (empty value lists) are left alone; use {@link #remove(String)} to
   * drop them.
   *
   * @param name   The directive name.
   * @param values The source values to remove.
   * @return This builder.
   * @throws IllegalArgumentException if {@code name} is not a valid directive name, or a value is null, empty, or
   *                                  contains {@code ;} or whitespace.
   */
  public CSP removeDirective(String name, String... values) {
    validateDirectiveName(name);
    for (String v : values) {
      validateValue(v);
    }

    List<String> list = directives.get(name);
    if (list == null || list.isEmpty()) {
      return this;
    }

    for (String v : values) {
      list.remove(v);
    }

    if (list.isEmpty()) {
      directives.remove(name);
    }

    return this;
  }

  /**
   * Removes source values from the {@code font-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeFontSrc(String... sources) {
    return removeDirective("font-src", sources);
  }

  /**
   * Removes source values from the {@code form-action} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeFormAction(String... sources) {
    return removeDirective("form-action", sources);
  }

  /**
   * Removes source values from the {@code frame-ancestors} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeFrameAncestors(String... sources) {
    return removeDirective("frame-ancestors", sources);
  }

  /**
   * Removes source values from the {@code frame-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeFrameSrc(String... sources) {
    return removeDirective("frame-src", sources);
  }

  /**
   * Removes source values from the {@code img-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeImgSrc(String... sources) {
    return removeDirective("img-src", sources);
  }

  /**
   * Removes source values from the {@code manifest-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeManifestSrc(String... sources) {
    return removeDirective("manifest-src", sources);
  }

  /**
   * Removes source values from the {@code media-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeMediaSrc(String... sources) {
    return removeDirective("media-src", sources);
  }

  /**
   * Removes source values from the {@code object-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeObjectSrc(String... sources) {
    return removeDirective("object-src", sources);
  }

  /**
   * Removes sandbox tokens from the {@code sandbox} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param tokens The sandbox tokens to remove.
   * @return This builder.
   */
  public CSP removeSandbox(String... tokens) {
    return removeDirective("sandbox", tokens);
  }

  /**
   * Removes source values from the {@code script-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeScriptSrc(String... sources) {
    return removeDirective("script-src", sources);
  }

  /**
   * Removes source values from the {@code style-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeStyleSrc(String... sources) {
    return removeDirective("style-src", sources);
  }

  /**
   * Removes source values from the {@code worker-src} directive. See {@link #removeDirective(String, String...)}.
   *
   * @param sources The source values to remove.
   * @return This builder.
   */
  public CSP removeWorkerSrc(String... sources) {
    return removeDirective("worker-src", sources);
  }

  /**
   * Replaces the {@code report-to} directive with the given reporting group.
   *
   * @param groupName The name of the reporting group.
   * @return This builder.
   */
  public CSP reportTo(String groupName) {
    return directive("report-to", groupName);
  }

  /**
   * Replaces the {@code report-uri} directive with the given report URIs. See {@link #directive(String, String...)}.
   *
   * @param uris The report URIs to set.
   * @return This builder.
   */
  public CSP reportUri(String... uris) {
    return directive("report-uri", uris);
  }

  /**
   * Replaces the {@code require-trusted-types-for} directive with the given sink groups.
   * See {@link #directive(String, String...)}.
   *
   * @param sinks The sink groups to set, such as {@code 'script'}.
   * @return This builder.
   */
  public CSP requireTrustedTypesFor(String... sinks) {
    return directive("require-trusted-types-for", sinks);
  }

  /**
   * Replaces the {@code sandbox} directive with the given sandbox tokens. See {@link #directive(String, String...)}.
   *
   * @param tokens The sandbox tokens to set.
   * @return This builder.
   */
  public CSP sandbox(String... tokens) {
    return directive("sandbox", tokens);
  }

  /**
   * Replaces the {@code script-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP scriptSrc(String... sources) {
    return directive("script-src", sources);
  }

  /**
   * Replaces the {@code style-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP styleSrc(String... sources) {
    return directive("style-src", sources);
  }

  /**
   * Replaces the {@code trusted-types} directive with the given policy names.
   * See {@link #directive(String, String...)}.
   *
   * @param policies The policy names to set.
   * @return This builder.
   */
  public CSP trustedTypes(String... policies) {
    return directive("trusted-types", policies);
  }

  /**
   * Adds the {@code upgrade-insecure-requests} flag directive.
   *
   * @return This builder.
   */
  public CSP upgradeInsecureRequests() {
    return directive("upgrade-insecure-requests");
  }

  /**
   * Adds or removes the {@code upgrade-insecure-requests} flag directive.
   *
   * @param on {@code true} to add the directive, {@code false} to remove it.
   * @return This builder.
   */
  public CSP upgradeInsecureRequests(boolean on) {
    if (on) {
      return directive("upgrade-insecure-requests");
    }
    return remove("upgrade-insecure-requests");
  }

  /**
   * Replaces the {@code worker-src} directive with the given source values. See {@link #directive(String, String...)}.
   *
   * @param sources The source values to set.
   * @return This builder.
   */
  public CSP workerSrc(String... sources) {
    return directive("worker-src", sources);
  }
}
