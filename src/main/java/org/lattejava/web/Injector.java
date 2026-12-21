/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web;

/**
 * Resolves instances by type. Any dependency injection library can supply this (e.g. Avaje's
 * {@code BeanScope::get}).
 *
 * @author Brian Pontarelli
 */
@FunctionalInterface
public interface Injector {
  /**
   * Returns an instance of the given type.
   *
   * @param <T>  The type of the instance.
   * @param type The class of the instance.
   * @return The instance.
   */
  <T> T get(Class<T> type);
}
