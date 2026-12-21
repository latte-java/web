/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web;

import module org.lattejava.http;

/**
 * The middleware chain. Calling {@link #next} invokes the next middleware, or the handler if no more middlewares
 * remain. Not calling {@link #next} short-circuits the chain.
 *
 * @author Brian Pontarelli
 */
@FunctionalInterface
public interface MiddlewareChain {
  /**
   * Invokes the next middleware, or the handler if no middlewares remain.
   *
   * @param req The request.
   * @param res The response.
   * @throws Exception If a downstream middleware or the handler fails.
   */
  void next(HTTPRequest req, HTTPResponse res) throws Exception;
}
