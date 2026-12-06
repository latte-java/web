/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests;

import module java.base;
import module java.net.http;
import module org.lattejava.web;
import module org.testng;

import static org.testng.Assert.*;

@SuppressWarnings("EmptyTryBlock")
public class BodyHandlingTest extends BaseWebTest {

  // Helper: a BodySupplier that reads the raw bytes as a UTF-8 String
  private static final BodySupplier<String> STRING_SUPPLIER =
      (req, _) -> new String(req.getBodyBytes(), StandardCharsets.UTF_8);

  @Test
  public void body_bodyVerbsHaveOverload() throws Exception {
    // Use case: Body-handling overloads are provided only for POST, PUT, and PATCH per RFC 9110 guidance. GET, DELETE,
    // and OPTIONS SHOULD NOT carry request bodies; use route() if you really need a body on those verbs. HEAD is
    // handled entirely by the HTTP server (routed to GET, body stripped) and is never visible to the framework. All
    // three overloads register and a POST with a body returns 200.
    try (var web = new Web()) {
      BodyHandler<String> h = (_, res, _) -> res.setStatus(200);
      web.post("/b", h, STRING_SUPPLIER);
      web.put("/c", h, STRING_SUPPLIER);
      web.patch("/e", h, STRING_SUPPLIER);
      web.start(PORT);

      HttpResponse<String> response = sendWithBody("POST", "/b", "x");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void body_handlerReceivesParsedBody() throws Exception {
    // Use case: The value returned by the BodySupplier is handed to the BodyHandler as its third argument. A POST of
    // "hello world" reaches the handler as that string, echoed back in headers with length 11.
    try (var web = new Web()) {
      BodyHandler<String> handler = (_, res, body) -> {
        res.setStatus(200);
        res.setHeader("X-Body-Length", String.valueOf(body.length()));
        res.setHeader("X-Body-Content", body);
      };

      web.post("/echo", handler, STRING_SUPPLIER);
      web.start(PORT);

      HttpResponse<String> response = sendWithBody("POST", "/echo", "hello world");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Body-Length").orElse(null), "11");
      assertEquals(response.headers().firstValue("X-Body-Content").orElse(null), "hello world");
    }
  }

  @Test
  public void body_middlewareRunsBeforeSupplier() throws Exception {
    // Use case: Per-route middleware runs before the body is parsed. The recorded order is middleware, then supplier,
    // then the handler with the parsed body.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.post("/traced",
          (_, res, body) -> {
            order.add("handler:" + body);
            res.setStatus(200);
          },
          (req, _) -> {
            order.add("supplier");
            return new String(req.getBodyBytes(), StandardCharsets.UTF_8);
          },
          (req, res, chain) -> {
            order.add("middleware");
            chain.next(req, res);
          }
      );
      web.start(PORT);

      sendWithBody("POST", "/traced", "payload");
      assertEquals(order, List.of("middleware", "supplier", "handler:payload"));
    }
  }

  @Test(expectedExceptions = NullPointerException.class)
  public void body_nullHandler_throws() {
    // Use case: Registering a body route with a null handler throws NullPointerException at registration.
    try (var _ = new Web().post("/x", null, STRING_SUPPLIER)) {
    }
  }

  @Test(expectedExceptions = NullPointerException.class)
  public void body_nullSupplier_throws() {
    // Use case: Registering a body route with a null BodySupplier throws NullPointerException at registration.
    try (var _ = new Web().post("/x", (_, _, _) -> {}, (BodySupplier<String>) null)) {
    }
  }

  @Test
  public void body_pathParametersAvailable() throws Exception {
    // Use case: A body route with a path parameter gets both. POST /users/42 gives the handler id=42 as a request
    // attribute and the parsed body "user-data".
    try (var web = new Web()) {
      web.post("/users/{id}", (req, res, body) -> {
        res.setStatus(200);
        res.setHeader("X-Id", (String) req.getAttribute("id"));
        res.setHeader("X-Body", body);
      }, STRING_SUPPLIER);
      web.start(PORT);

      HttpResponse<String> response = sendWithBody("POST", "/users/42", "user-data");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Id").orElse(null), "42");
      assertEquals(response.headers().firstValue("X-Body").orElse(null), "user-data");
    }
  }

  @Test
  public void body_perRouteMiddlewareAfterSupplier() throws Exception {
    // Use case: The middleware varargs still work when using the body-handler form, following the supplier argument.
    // The middleware wraps the handler: the headers it sets before and after chain.next() are on the response along
    // with the handler's X-Body header.
    try (var web = new Web()) {
      web.post("/wrapped",
          (_, res, body) -> {
            res.setStatus(200);
            res.setHeader("X-Body", body);
          },
          STRING_SUPPLIER,
          (req, res, chain) -> {
            res.setHeader("X-Pre", "set");
            chain.next(req, res);
            res.setHeader("X-Post", "set");
          }
      );
      web.start(PORT);

      HttpResponse<String> response = sendWithBody("POST", "/wrapped", "data");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Pre").orElse(null), "set");
      assertEquals(response.headers().firstValue("X-Post").orElse(null), "set");
      assertEquals(response.headers().firstValue("X-Body").orElse(null), "data");
    }
  }

  @Test
  public void body_routeMethod_acceptsMultipleVerbs() throws Exception {
    // Use case: route() with a body handler and the method list [POST, PUT] registers both verbs. Each request returns
    // 200 with its own method and parsed body echoed in headers.
    try (var web = new Web()) {
      web.route(List.of("POST", "PUT"), "/multi",
          (req, res, body) -> {
            res.setStatus(200);
            res.setHeader("X-Method", req.getMethod().name());
            res.setHeader("X-Body", body);
          },
          STRING_SUPPLIER
      );
      web.start(PORT);

      HttpResponse<String> resp = sendWithBody("POST", "/multi", "p");
      assertEquals(resp.statusCode(), 200);
      assertEquals(resp.headers().firstValue("X-Method").orElse(null), "POST");
      assertEquals(resp.headers().firstValue("X-Body").orElse(null), "p");

      resp = sendWithBody("PUT", "/multi", "q");
      assertEquals(resp.statusCode(), 200);
      assertEquals(resp.headers().firstValue("X-Method").orElse(null), "PUT");
      assertEquals(resp.headers().firstValue("X-Body").orElse(null), "q");
    }
  }

  @Test
  public void body_route_escapeHatchForNonBodyVerbs() throws Exception {
    // Use case: Developers who explicitly want a body on DELETE (or any non-standard verb) use route(). A DELETE with a
    // body reaches the handler with the body parsed and returns 200.
    try (var web = new Web()) {
      web.route(List.of("DELETE"), "/items/{id}",
          (_, res, body) -> {
            res.setStatus(200);
            res.setHeader("X-Body", body);
          },
          STRING_SUPPLIER
      );
      web.start(PORT);

      HttpResponse<String> response = sendWithBody("DELETE", "/items/42", "reason=cleanup");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Body").orElse(null), "reason=cleanup");
    }
  }

  @Test
  public void body_supplierException_propagatesToServer() throws Exception {
    // Use case: If the supplier throws a RuntimeException, the exception propagates to HTTPServer, which returns 500.
    try (var web = new Web()) {
      web.post("/boom", (_, res, _) -> res.setStatus(200), (_, _) -> {
        throw new RuntimeException("supplier failed");
      });
      web.start(PORT);

      HttpResponse<String> response = sendWithBody("POST", "/boom", "data");
      assertEquals(response.statusCode(), 500);
    }
  }

  @Test
  public void body_supplierReturnsNull_handlerCalledWithNullBody() throws Exception {
    // Use case: A supplier returning null signals an empty (but valid) body. The handler is invoked with a null body
    // and decides whether that is acceptable; here it returns 200 with X-Body-Null: true.
    try (var web = new Web()) {
      BodySupplier<String> emptySupplier = (_, _) -> null;
      web.post("/validated", (_, res, body) -> {
        res.setStatus(200);
        res.setHeader("X-Body-Null", String.valueOf(body == null));
      }, emptySupplier);
      web.start(PORT);

      HttpResponse<String> response = sendWithBody("POST", "/validated", "anything");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Body-Null").orElse(null), "true");
    }
  }

  @Test
  public void body_supplierThrowsHTTPException_renderedBySafetyNet() throws Exception {
    // Use case: A supplier that throws an HTTPException (here BadRequestException) is rendered by the framework's
    // baseline safety net even when no ExceptionHandler is installed. The response is 400 with the exception's name and
    // message as JSON, and the handler is not invoked.
    try (var web = new Web()) {
      BodySupplier<String> rejectingSupplier = (_, _) -> {
        throw new BadRequestException("body was rejected");
      };
      web.post("/validated", (_, res, _) -> {
        res.setStatus(200);
        res.setHeader("X-Handler-Ran", "yes");
      }, rejectingSupplier);
      web.start(PORT);

      HttpResponse<String> response = sendWithBody("POST", "/validated", "anything");
      assertEquals(response.statusCode(), 400);
      assertEquals(response.body(), "{\"error\":\"BadRequestException\", \"message\":\"body was rejected\"}");
      assertNull(response.headers().firstValue("X-Handler-Ran").orElse(null));
    }
  }
}
