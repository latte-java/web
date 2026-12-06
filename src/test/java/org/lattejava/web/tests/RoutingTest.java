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

public class RoutingTest extends BaseWebTest {

  @Test
  public void delete() throws Exception {
    // Use case: A route registered with delete() answers a DELETE request and the handler's 204 comes back.
    try (var web = new Web()) {
      web.delete("/test", (_, res) -> res.setStatus(204));
      web.start(PORT);

      HttpResponse<String> response = send("DELETE", "/test");
      assertEquals(response.statusCode(), 204);
    }
  }

  @Test
  public void get() throws Exception {
    // Use case: A route registered with get() answers a GET request and the handler's 200 comes back.
    try (var web = new Web()) {
      web.get("/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/test");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void options() throws Exception {
    // Use case: A route registered with options() answers an OPTIONS request and the handler's 206 comes back.
    try (var web = new Web()) {
      web.options("/test", (_, res) -> res.setStatus(206));
      web.start(PORT);

      HttpResponse<String> response = send("OPTIONS", "/test");
      assertEquals(response.statusCode(), 206);
    }
  }

  @Test
  public void patch() throws Exception {
    // Use case: A route registered with patch() answers a PATCH request and the handler's 203 comes back.
    try (var web = new Web()) {
      web.patch("/test", (_, res) -> res.setStatus(203));
      web.start(PORT);

      HttpResponse<String> response = send("PATCH", "/test");
      assertEquals(response.statusCode(), 203);
    }
  }

  @Test
  public void post() throws Exception {
    // Use case: A route registered with post() answers a POST request and the handler's 201 comes back.
    try (var web = new Web()) {
      web.post("/test", (_, res) -> res.setStatus(201));
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/test");
      assertEquals(response.statusCode(), 201);
    }
  }

  @Test
  public void prefix() throws Exception {
    // Use case: A route registered as /users inside prefix("/api") is served at /api/users and returns 200.
    try (var web = new Web()) {
      web.prefix("/api", r -> r.get("/users", (_, res) -> res.setStatus(200)));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/api/users");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void prefix_chaining() throws Exception {
    // Use case: prefix() returns the parent Web, so a route chained after it is registered without the prefix. GET
    // /api/users returns 200 and GET /health returns 204.
    try (var web = new Web()) {
      web.prefix("/api", r -> r.get("/users", (_, res) -> res.setStatus(200))).get("/health", (_, res) -> res.setStatus(204));
      web.start(PORT);

      // Verify the prefixed route
      HttpResponse<String> response1 = send("GET", "/api/users");
      assertEquals(response1.statusCode(), 200);

      // Verify the chained route is NOT prefixed
      HttpResponse<String> response2 = send("GET", "/health");
      assertEquals(response2.statusCode(), 204);
    }
  }

  @Test
  public void prefix_nested() throws Exception {
    // Use case: Prefixes nest. A route registered under /api and then /admin is served at /api/admin/stats and returns
    // 200.
    try (var web = new Web()) {
      web.prefix("/api", r -> r.prefix("/admin", r2 -> r2.get("/stats", (_, res) -> res.setStatus(200))));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/api/admin/stats");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void prefix_withPathParams() throws Exception {
    // Use case: A path parameter in a prefixed route is still captured. GET /api/users/42 returns 200 and the handler
    // reads id=42 from the request attributes.
    try (var web = new Web()) {
      web.prefix("/api", r -> r.get("/users/{id}", (req, res) -> {
        res.setStatus(200);
        res.setHeader("X-User-Id", (String) req.getAttribute("id"));
      }));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/api/users/42");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-User-Id").orElse(""), "42");
    }
  }

  @Test
  public void put() throws Exception {
    // Use case: A route registered with put() answers a PUT request and the handler's 202 comes back.
    try (var web = new Web()) {
      web.put("/test", (_, res) -> res.setStatus(202));
      web.start(PORT);

      HttpResponse<String> response = send("PUT", "/test");
      assertEquals(response.statusCode(), 202);
    }
  }

  @Test
  public void route_404_hasEmptyBody() throws Exception {
    // Use case: A request for a path with no route gets a 404 with an empty body and Content-Length: 0.
    try (var web = new Web()) {
      web.get("/exists", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/missing");
      assertEquals(response.statusCode(), 404);
      assertEquals(response.body(), "");
      assertEquals(response.headers().firstValue("Content-Length").orElse(null), "0");
    }
  }

  @Test
  public void route_405_aggregatesAllowedMethods() throws Exception {
    // Use case: GET, PUT, and DELETE are registered separately on the same path. A POST to it returns 405 with an Allow
    // header listing all three in registration order.
    try (var web = new Web()) {
      web.get("/resource", (_, res) -> res.setStatus(200));
      web.put("/resource", (_, res) -> res.setStatus(200));
      web.delete("/resource", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/resource");
      assertEquals(response.statusCode(), 405);
      assertEquals(response.headers().firstValue("Allow").orElse(""), "GET, PUT, DELETE");
    }
  }

  @Test
  public void route_405_hasEmptyBody() throws Exception {
    // Use case: A request with the wrong method for a registered path gets a 405 with an empty body and Content-Length:
    // 0.
    try (var web = new Web()) {
      web.get("/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/test");
      assertEquals(response.statusCode(), 405);
      assertEquals(response.body(), "");
      assertEquals(response.headers().firstValue("Content-Length").orElse(null), "0");
    }
  }

  @Test
  public void route_backtrackingFromStaticDeadEnd() throws Exception {
    // Use case: GET /users/new/posts starts down the static [new] branch, which only leads to /profile. The matcher
    // backtracks to /users/{id}/posts and returns 200 with id=new.
    try (var web = new Web()) {
      web.get("/users/{id}/posts", (req, res) -> {
        res.setStatus(200);
        res.setHeader("X-Id", (String) req.getAttribute("id"));
      });
      web.get("/users/new/profile", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/users/new/posts");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Id").orElse(""), "new");
    }
  }

  @Test
  public void route_bothBranchesMethodMismatch_aggregatesAllow() throws Exception {
    // Use case: The static route /users/new has GET and the param route /users/{id} has DELETE. A POST to /users/new
    // matches both paths but neither method, so the response is 405 with an Allow header holding both methods, static
    // branch first: "GET, DELETE".
    try (var web = new Web()) {
      web.get("/users/new", (_, res) -> res.setStatus(200));
      web.delete("/users/{id}", (_, res) -> res.setStatus(204));
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/users/new");
      assertEquals(response.statusCode(), 405);
      String allow = response.headers().firstValue("Allow").orElse("");
      // Must contain both methods — order is static-first, param-second
      assertEquals(allow, "GET, DELETE");
    }
  }

  @Test
  public void route_consecutiveSlashes() throws Exception {
    // Use case: RFC 3986 allows empty segments, so /foo//bar has three segments [foo, "", bar]. A route registered with
    // that path spec matches a request for the same path and returns 200.
    try (var web = new Web()) {
      web.get("/foo//bar", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/foo//bar");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void route_consecutiveSlashes_doNotMatchNormalizedPath() throws Exception {
    // Use case: /foo//bar and /foo/bar are distinct routes because there is no implicit normalization. With only
    // /foo//bar registered, GET /foo/bar returns 404.
    try (var web = new Web()) {
      web.get("/foo//bar", (_, res) -> res.setStatus(200));
      web.start(PORT);

      // Request /foo/bar should NOT match /foo//bar
      HttpResponse<String> response = send("GET", "/foo/bar");
      assertEquals(response.statusCode(), 404);
    }
  }

  @Test
  public void route_duplicateMethodInList_isDeduplicated() throws Exception {
    // Use case: Duplicate methods passed to route(), including one in a different case ("GET", "GET", "get"), are
    // silently deduplicated to a single registration. Registration succeeds and GET returns 200.
    try (var web = new Web()) {
      web.route(java.util.List.of("GET", "GET", "get"), "/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/test");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void route_literalBeatsParam() throws Exception {
    // Use case: /users/{id} and /users/new are both registered for GET, with the param route first. GET /users/new
    // reaches the literal route (X-Match: literal) regardless of registration order.
    try (var web = new Web()) {
      web.get("/users/{id}", (_, res) -> {
        res.setStatus(200);
        res.setHeader("X-Match", "param");
      });
      web.get("/users/new", (_, res) -> {
        res.setStatus(200);
        res.setHeader("X-Match", "literal");
      });
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/users/new");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Match").orElse(""), "literal");
    }
  }

  @Test
  public void route_literalMethodMismatch_fallsThroughToParam() throws Exception {
    // Use case: The static path /users/new matches the request path but only has GET. A POST falls through to the param
    // route /users/{id}, which has POST, and returns 201 with id=new.
    try (var web = new Web()) {
      web.get("/users/new", (_, res) -> {
        res.setStatus(200);
        res.setHeader("X-Match", "literal");
      });
      web.post("/users/{id}", (req, res) -> {
        res.setStatus(201);
        res.setHeader("X-Match", "param");
        res.setHeader("X-Id", (String) req.getAttribute("id"));
      });
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/users/new");
      assertEquals(response.statusCode(), 201);
      assertEquals(response.headers().firstValue("X-Match").orElse(null), "param");
      assertEquals(response.headers().firstValue("X-Id").orElse(null), "new");
    }
  }

  @Test
  public void route_literalSegmentMatchesEncodedRequestPath() throws Exception {
    // Use case: Request paths are never decoded before matching, so percent-encoded bytes stay part of the segment. GET
    // /hello%20 has the segment "hello%20", which does not equal the registered literal "hello", and returns 404.
    try (var web = new Web()) {
      web.get("/hello", (_, res) -> res.setStatus(200));
      web.start(PORT);

      // Request /hello%20 — the trailing %20 is part of the segment, path becomes "hello%20" != "hello"
      HttpResponse<String> response = send("GET", "/hello%20");
      assertEquals(response.statusCode(), 404);
    }
  }

  @Test
  public void route_matchesMethod() throws Exception {
    // Use case: A route registered through route() with the method list [GET] answers a GET request with 200.
    try (var web = new Web()) {
      web.route(List.of("GET"), "/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/test");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void route_methodsAreUpperCased() throws Exception {
    // Use case: A lowercase method name passed to route() ("get") is upper-cased at registration, so a real GET request
    // matches and returns 200.
    try (var web = new Web()) {
      web.route(List.of("get"), "/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/test");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void route_multipleMethodsOnSameRoute() throws Exception {
    // Use case: A single route() call with GET and POST registers the handler for both verbs. A GET and a POST to /form
    // each return 200.
    try (var web = new Web()) {
      web.route(List.of("GET", "POST"), "/form", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response1 = send("GET", "/form");
      assertEquals(response1.statusCode(), 200);

      HttpResponse<String> response2 = send("POST", "/form");
      assertEquals(response2.statusCode(), 200);
    }
  }

  @Test
  public void route_noPathMatch_returns404() throws Exception {
    // Use case: With only /test registered through route(), GET /other returns 404.
    try (var web = new Web()) {
      web.route(List.of("GET"), "/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/other");
      assertEquals(response.statusCode(), 404);
    }
  }

  @Test
  public void route_pathParameter() throws Exception {
    // Use case: A {id} segment registered through route() captures the matching request segment. GET /users/42 returns
    // 200 and the handler reads id=42 from the request attributes.
    try (var web = new Web()) {
      web.route(List.of("GET"), "/users/{id}", (req, res) -> {
        res.setStatus(200);
        res.setHeader("X-User-Id", (String) req.getAttribute("id"));
      });
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/users/42");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-User-Id").orElse(""), "42");
    }
  }

  @Test
  public void route_pathParameter_capturesEncodedValueVerbatim() throws Exception {
    // Use case: The client sends a percent-encoded segment and the framework captures it as-is without decoding;
    // decoding is the application's responsibility. GET /users/john%20doe gives the handler the id "john%20doe".
    try (var web = new Web()) {
      web.get("/users/{id}", (req, res) -> {
        res.setStatus(200);
        res.setHeader("X-Captured-Id", (String) req.getAttribute("id"));
      });
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/users/john%20doe");
      assertEquals(response.statusCode(), 200);
      // Raw encoded form, NOT decoded to "john doe"
      assertEquals(response.headers().firstValue("X-Captured-Id").orElse(null), "john%20doe");
    }
  }

  @Test
  public void route_rootPath() throws Exception {
    // Use case: A route registered at "/" answers GET / with 200.
    try (var web = new Web()) {
      web.get("/", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void route_trailingSlashDistinct_bothRegistered() throws Exception {
    // Use case: /foo and /foo/ are separate routes and both can be registered. Each request reaches its own handler:
    // X-Match is no-slash for /foo and with-slash for /foo/.
    try (var web = new Web()) {
      web.get("/foo", (_, res) -> {
        res.setStatus(200);
        res.setHeader("X-Match", "no-slash");
      });
      web.get("/foo/", (_, res) -> {
        res.setStatus(200);
        res.setHeader("X-Match", "with-slash");
      });
      web.start(PORT);

      HttpResponse<String> response1 = send("GET", "/foo");
      assertEquals(response1.statusCode(), 200);
      assertEquals(response1.headers().firstValue("X-Match").orElse(null), "no-slash");

      HttpResponse<String> response2 = send("GET", "/foo/");
      assertEquals(response2.statusCode(), 200);
      assertEquals(response2.headers().firstValue("X-Match").orElse(null), "with-slash");
    }
  }

  @Test
  public void route_trailingSlashDistinct_withSlashMatches() throws Exception {
    // Use case: With only /foo/ registered, GET /foo/ reaches that handler and returns 200 with X-Match: with-slash.
    try (var web = new Web()) {
      web.get("/foo/", (_, res) -> {
        res.setStatus(200);
        res.setHeader("X-Match", "with-slash");
      });
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/foo/");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Match").orElse(null), "with-slash");
    }
  }

  @Test
  public void route_trailingSlashDistinct_withoutSlashReturns404() throws Exception {
    // Use case: With only /foo/ registered, GET /foo returns 404 because the trailing slash is significant.
    try (var web = new Web()) {
      web.get("/foo/", (_, res) -> res.setStatus(200));
      web.start(PORT);

      // Only /foo/ is registered; /foo should return 404
      HttpResponse<String> response = send("GET", "/foo");
      assertEquals(response.statusCode(), 404);
    }
  }

  @Test
  public void route_validComplexPath_succeeds() throws Exception {
    // Use case: A path spec mixing a hyphen, a tilde, and two parameters in separate segments is accepted. GET
    // /api-v1/~bob/posts/42/comments/99 returns 200 with postId=42 and commentId=99.
    try (var web = new Web()) {
      web.get("/api-v1/~bob/posts/{postId}/comments/{commentId}", (req, res) -> {
        res.setStatus(200);
        res.setHeader("X-Post", (String) req.getAttribute("postId"));
        res.setHeader("X-Comment", (String) req.getAttribute("commentId"));
      });
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/api-v1/~bob/posts/42/comments/99");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Post").orElse(""), "42");
      assertEquals(response.headers().firstValue("X-Comment").orElse(""), "99");
    }
  }

  @Test
  public void route_validSubDelims_succeeds() throws Exception {
    // Use case: RFC 3986 sub-delimiters ($ and &) are legal in a literal segment. The route registers and a request for
    // the same path returns 200.
    try (var web = new Web()) {
      web.get("/path$with&sub-delims", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/path$with&sub-delims");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test
  public void route_wrongMethod_returns405() throws Exception {
    // Use case: With only GET registered through route(), POST /test returns 405 with Allow: GET.
    try (var web = new Web()) {
      web.route(List.of("GET"), "/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/test");
      assertEquals(response.statusCode(), 405);
      assertEquals(response.headers().firstValue("Allow").orElse(""), "GET");
    }
  }
}
