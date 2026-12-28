/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.benchmark.model;

import org.lattejava.json.JSON;

@JSON
public record User(long id, String email, String firstName, String lastName, boolean active, long insertInstant) {
}
