/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.benchmark;

import module org.lattejava.web;

import io.avaje.inject.BeanScope;
import org.lattejava.web.benchmark.controller.UserController;

public class Main {
  public static void main(String[] args) throws Exception {
    BeanScope scope = BeanScope.builder().build();
    Web web = new Web();
    web.addShutdownTask(scope::close)
       .injector(scope::get)
       .prefix("/api", api -> api.prefix("/users", users -> users.get("/{id}", web.inject(UserController.class, UserController::get))))
       .start(8080);

    System.out.println("Latte Web benchmark server started on port 8080");
    Thread.currentThread().join();
  }
}
