/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.injection;

import module java.base;
import module java.net.http;
import module org.lattejava.web;
import module org.testng;

import io.avaje.inject.BeanScope;
import org.lattejava.web.tests.BaseWebTest;

import static org.testng.Assert.*;

public class InjectorTest extends BaseWebTest {
  private static final BodySupplier<String> STRING_SUPPLIER =
      (req, _) -> new String(req.getBodyBytes(), StandardCharsets.UTF_8);

  @Test
  public void bodyHandler() throws Exception {
    // Use case: A BodyHandler and a per-route middleware are both resolved from the injector. POST /users/2 with the
    // body "Daniel" returns 201 and the middleware records the path in the audit log. A GET for the same user then
    // returns "Hello, Daniel", so both handlers were wired to the same UserService.
    try (var scope = BeanScope.builder().build(); var web = new Web()) {
      web.injector(scope::get)
         .post("/users/{id}", web.inject(CreateUserHandler.class, CreateUserHandler::handle), STRING_SUPPLIER,
             web.inject(AuditMiddleware.class))
         .get("/users/{id}", web.inject(UserHandler.class, UserHandler::handle))
         .start(PORT);

      assertEquals(sendWithBody("POST", "/users/2", "Daniel").statusCode(), 201);
      assertEquals(scope.get(AuditLog.class).paths(), List.of("/users/2"));

      HttpResponse<String> response = send("GET", "/users/2");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.body(), "Hello, Daniel");
    }
  }

  @Test
  public void controller() throws Exception {
    // Use case: Two methods of one prototype-scoped controller class are bound to different routes. Each request builds
    // a new controller (the instance counter goes from 0 to 1 to 2). The POST returns 201 and is audited, and the GET
    // returns "Hello, Emily".
    try (var scope = BeanScope.builder().build(); var web = new Web()) {
      web.injector(scope::get)
         .get("/users/{id}", web.inject(UserController.class, UserController::show))
         .post("/users/{id}", web.inject(UserController.class, UserController::create), STRING_SUPPLIER,
             web.inject(AuditMiddleware.class))
         .start(PORT);

      InstanceCounter counter = scope.get(InstanceCounter.class);
      assertEquals(counter.count(), 0);

      assertEquals(sendWithBody("POST", "/users/3", "Emily").statusCode(), 201);
      assertEquals(counter.count(), 1);
      assertEquals(scope.get(AuditLog.class).paths(), List.of("/users/3"));

      HttpResponse<String> response = send("GET", "/users/3");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.body(), "Hello, Emily");
      assertEquals(counter.count(), 2);
    }
  }

  @Test
  public void handler() throws Exception {
    // Use case: A Handler class resolved from the injector gets its Greeter and UserService through its constructor.
    // GET /users/1 returns 200 with "Hello, Brian" and an unknown id returns the handler's 404.
    try (var scope = BeanScope.builder().build(); var web = new Web()) {
      web.injector(scope::get)
         .get("/users/{id}", web.inject(UserHandler.class, UserHandler::handle))
         .start(PORT);

      HttpResponse<String> response = send("GET", "/users/1");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.body(), "Hello, Brian");

      assertEquals(send("GET", "/users/missing").statusCode(), 404);
    }
  }

  @Test
  public void handlerCreatedPerRequest() throws Exception {
    // Use case: An injected handler is looked up from the injector on each request and never at registration. With a
    // prototype-scoped handler the instance counter is 0 after start() and 2 after two requests.
    try (var scope = BeanScope.builder().build(); var web = new Web()) {
      web.injector(scope::get)
         .get("/count", web.inject(CountingHandler.class, CountingHandler::handle))
         .start(PORT);

      InstanceCounter counter = scope.get(InstanceCounter.class);
      assertEquals(counter.count(), 0);

      assertEquals(send("GET", "/count").statusCode(), 204);
      assertEquals(send("GET", "/count").statusCode(), 204);
      assertEquals(counter.count(), 2);
    }
  }

  @Test
  public void middleware() throws Exception {
    // Use case: A Middleware class resolved from the injector is installed globally. The request still reaches the
    // handler ("Hello, Brian"), the response carries X-Audited: true, and the audit log holds the request path.
    try (var scope = BeanScope.builder().build(); var web = new Web()) {
      web.injector(scope::get)
         .install(web.inject(AuditMiddleware.class))
         .get("/users/{id}", web.inject(UserHandler.class, UserHandler::handle))
         .start(PORT);

      HttpResponse<String> response = send("GET", "/users/1");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.body(), "Hello, Brian");
      assertEquals(response.headers().firstValue("X-Audited").orElse(null), "true");
      assertEquals(scope.get(AuditLog.class).paths(), List.of("/users/1"));
    }
  }

  @Test
  public void noInjector() {
    // Use case: inject() is called on a Web that has no injector configured. Both the handler form and the middleware
    // form throw IllegalStateException with a message containing "No injector configured".
    try (var web = new Web()) {
      IllegalStateException handlerEx = expectThrows(IllegalStateException.class,
          () -> web.inject(UserHandler.class, UserHandler::handle));
      assertTrue(handlerEx.getMessage().contains("No injector configured"));

      IllegalStateException middlewareEx = expectThrows(IllegalStateException.class,
          () -> web.inject(AuditMiddleware.class));
      assertTrue(middlewareEx.getMessage().contains("No injector configured"));
    }
  }

  @Test
  public void prefix() throws Exception {
    // Use case: A prefix child Web uses the injector configured on its parent. A handler injected through the child is
    // served at /api/users/1 and returns "Hello, Brian".
    try (var scope = BeanScope.builder().build(); var web = new Web()) {
      web.injector(scope::get)
         .prefix("/api", api -> api.get("/users/{id}", api.inject(UserHandler.class, UserHandler::handle)))
         .start(PORT);

      HttpResponse<String> response = send("GET", "/api/users/1");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.body(), "Hello, Brian");
    }
  }
}
