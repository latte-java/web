/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.benchmark.controller;

import module java.base;
import module org.lattejava.http;

import io.avaje.inject.Prototype;
import org.lattejava.web.benchmark.model.User;
import org.lattejava.web.benchmark.model.internal.UserJSON;
import org.lattejava.web.benchmark.service.UserService;

@Prototype
public class UserController {
  private final UserService users;

  public UserController(UserService users) {
    this.users = users;
  }

  public void get(HTTPRequest req, HTTPResponse res) throws Exception {
    long id;
    try {
      id = Long.parseLong((String) req.getAttribute("id"));
    } catch (NumberFormatException e) {
      res.setStatus(400);
      return;
    }

    Optional<User> user = users.find(id);
    if (user.isEmpty()) {
      res.setStatus(404);
      return;
    }

    res.setStatus(200);
    res.setContentType("application/json");
    res.getOutputStream().write(UserJSON.toJSONBytes(user.get()));
  }
}
