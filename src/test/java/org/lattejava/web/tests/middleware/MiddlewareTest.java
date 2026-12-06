/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.middleware;

import module java.net.http;
import module org.lattejava.web;
import module org.testng;

import org.lattejava.web.tests.*;

import static org.testng.Assert.*;

public class MiddlewareTest extends BaseWebTest {

  @Test
  public void middleware_404OutsidePrefix_doesNotRunPrefixMiddlewares() throws Exception {
    // Use case: A request for /other matches no route and falls outside the /api prefix. The response is 404, the root
    // middleware runs, and the /api middleware does not.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.install((req, res, chain) -> {
        order.add("root");
        chain.next(req, res);
      });
      web.prefix("/api", api -> api.install((req, res, chain) -> {
        order.add("api-mw");
        chain.next(req, res);
      }));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/other");
      assertEquals(response.statusCode(), 404);
      assertEquals(order, java.util.List.of("root"));
    }
  }

  @Test
  public void middleware_405_doesNotRunAnyMiddlewares() throws Exception {
    // Use case: A POST hits /api/users, which only has a GET route. The response is 405 and neither the root middleware
    // nor the /api middleware runs.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.install((req, res, chain) -> {
        order.add("root");
        chain.next(req, res);
      });
      web.prefix("/api", api -> {
        api.install((req, res, chain) -> {
          order.add("api-mw");
          chain.next(req, res);
        });
        api.get("/users", (_, res) -> res.setStatus(200));
      });
      web.start(PORT);

      HttpResponse<String> response = send("POST", "/api/users");
      assertEquals(response.statusCode(), 405);
      assertEquals(order, java.util.List.of());
    }
  }

  @Test
  public void middleware_canModifyResponseAfterHandler() throws Exception {
    // Use case: A middleware sets a header after chain.next() returns. The handler's 200 response carries
    // X-Post-Handler: yes.
    try (var web = new Web()) {
      web.install((req, res, chain) -> {
        chain.next(req, res);
        // After handler ran
        res.setHeader("X-Post-Handler", "yes");
      });
      web.get("/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/test");
      assertEquals(response.statusCode(), 200);
      assertEquals(response.headers().firstValue("X-Post-Handler").orElse(null), "yes");
    }
  }

  @Test
  public void middleware_executionOrder_filteredGlobalThenPerRoute() throws Exception {
    // Use case: A global FilteredMiddleware is scoped to /invalid and the request is for /test. The filtered middleware
    // is skipped while the chain continues, so the order is g2, r1, r2, handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.get("/test",
          (_, res) -> {
            order.add("handler");
            res.setStatus(200);
          },
          (req, res, chain) -> {
            order.add("r1");
            chain.next(req, res);
          },
          (req, res, chain) -> {
            order.add("r2");
            chain.next(req, res);
          }
      );
      web.install(new FilteredMiddleware("/invalid", (req, res, chain) -> {
        order.add("g1");
        chain.next(req, res);
      }));
      web.install((req, res, chain) -> {
        order.add("g2");
        chain.next(req, res);
      });
      web.start(PORT);

      send("GET", "/test");
      assertEquals(order, java.util.List.of("g2", "r1", "r2", "handler"));
    }
  }

  @Test
  public void middleware_executionOrder_globalThenPerRoute() throws Exception {
    // Use case: A route has two per-route middlewares and two global middlewares are installed. The globals run first
    // in install order, then the per-route middlewares in argument order, then the handler: g1, g2, r1, r2, handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.get("/test",
          (_, res) -> {
            order.add("handler");
            res.setStatus(200);
          },
          (req, res, chain) -> {
            order.add("r1");
            chain.next(req, res);
          },
          (req, res, chain) -> {
            order.add("r2");
            chain.next(req, res);
          }
      );
      web.install((req, res, chain) -> {
        order.add("g1");
        chain.next(req, res);
      });
      web.install((req, res, chain) -> {
        order.add("g2");
        chain.next(req, res);
      });
      web.start(PORT);

      send("GET", "/test");
      assertEquals(order, java.util.List.of("g1", "g2", "r1", "r2", "handler"));
    }
  }

  @Test
  public void middleware_executionOrder_perRouteThenGlobal() throws Exception {
    // Use case: The route and its per-route middlewares are registered before the global middlewares are installed.
    // Registration order doesn't matter: the globals still run first and the order is g1, g2, r1, r2, handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.get("/test",
          (_, res) -> {
            order.add("handler");
            res.setStatus(200);
          },
          (req, res, chain) -> {
            order.add("r1");
            chain.next(req, res);
          },
          (req, res, chain) -> {
            order.add("r2");
            chain.next(req, res);
          }
      );
      web.install((req, res, chain) -> {
        order.add("g1");
        chain.next(req, res);
      });
      web.install((req, res, chain) -> {
        order.add("g2");
        chain.next(req, res);
      });
      web.start(PORT);

      send("GET", "/test");
      assertEquals(order, java.util.List.of("g1", "g2", "r1", "r2", "handler"));
    }
  }

  @Test
  public void middleware_installAfterRouteInSamePrefix_stillApplies() throws Exception {
    // Use case: Inside a prefix block the route is registered before the middleware is installed. The middleware still
    // runs ahead of the handler: api-mw, handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.prefix("/api", api -> {
        api.get("/users", (_, res) -> {
          order.add("handler");
          res.setStatus(200);
        });
        api.install((req, res, chain) -> {
          order.add("api-mw");
          chain.next(req, res);
        });
      });
      web.start(PORT);

      send("GET", "/api/users");
      assertEquals(order, java.util.List.of("api-mw", "handler"));
    }
  }

  @Test(expectedExceptions = IllegalStateException.class)
  public void middleware_installAfterStart_throws() {
    // Use case: Calling install() after the server has started throws IllegalStateException because registration is
    // locked.
    try (var web = new Web()) {
      web.start(PORT);
      web.install((req, res, chain) -> chain.next(req, res));
    }
  }

  @Test
  public void middleware_installInsidePrefix_doesNotApplyOutside() throws Exception {
    // Use case: A middleware installed inside the /api prefix runs for /api/users and is skipped for /other, giving
    // api-mw, api-handler, other-handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.prefix("/api", api -> {
        api.install((req, res, chain) -> {
          order.add("api-mw");
          chain.next(req, res);
        });
        api.get("/users", (_, res) -> {
          order.add("api-handler");
          res.setStatus(200);
        });
      });
      web.get("/other", (_, res) -> {
        order.add("other-handler");
        res.setStatus(200);
      });
      web.start(PORT);

      send("GET", "/api/users");
      send("GET", "/other");

      assertEquals(order, java.util.List.of("api-mw", "api-handler", "other-handler"));
    }
  }

  @Test
  public void middleware_installedGlobal_runsForAllRoutes() throws Exception {
    // Use case: A middleware installed at the root runs once for each request to /a and /b, ahead of each handler:
    // global, handler-a, global, handler-b.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.install((req, res, chain) -> {
        order.add("global");
        chain.next(req, res);
      });
      web.get("/a", (_, res) -> {
        order.add("handler-a");
        res.setStatus(200);
      });
      web.get("/b", (_, res) -> {
        order.add("handler-b");
        res.setStatus(200);
      });
      web.start(PORT);

      send("GET", "/a");
      send("GET", "/b");

      assertEquals(order, java.util.List.of("global", "handler-a", "global", "handler-b"));
    }
  }

  @Test
  public void middleware_multipleInstallCalls_appendInOrder() throws Exception {
    // Use case: One install() call adds a single middleware and a second call adds two more. They run in the order they
    // were added across both calls: first, second, third, handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.install(
          (req, res, chain) -> {
            order.add("first");
            chain.next(req, res);
          }
      );
      web.install(
          (req, res, chain) -> {
            order.add("second");
            chain.next(req, res);
          },
          (req, res, chain) -> {
            order.add("third");
            chain.next(req, res);
          }
      );
      web.get("/test", (_, res) -> {
        order.add("handler");
        res.setStatus(200);
      });
      web.start(PORT);

      send("GET", "/test");
      assertEquals(order, java.util.List.of("first", "second", "third", "handler"));
    }
  }

  @Test
  public void middleware_multipleInstallsOnSamePrefix_preserveOrder() throws Exception {
    // Use case: Two install() calls inside the same prefix block. The middlewares run in install order before the
    // handler: a, b, handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.prefix("/api", api -> {
        api.install((req, res, chain) -> {
          order.add("a");
          chain.next(req, res);
        });
        api.install((req, res, chain) -> {
          order.add("b");
          chain.next(req, res);
        });
        api.get("/users", (_, res) -> {
          order.add("handler");
          res.setStatus(200);
        });
      });
      web.start(PORT);

      send("GET", "/api/users");
      assertEquals(order, java.util.List.of("a", "b", "handler"));
    }
  }

  @Test
  public void middleware_nestedPrefix_outerRunsBeforeInner() throws Exception {
    // Use case: Middlewares are installed at the root, on /api, and on the nested /api/v1 prefix. A request to
    // /api/v1/users runs them from the outside in: root, api, v1, handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.install((req, res, chain) -> {
        order.add("root");
        chain.next(req, res);
      });
      web.prefix("/api", api -> api.install((req, res, chain) -> {
        order.add("api");
        chain.next(req, res);
      }).prefix("/v1", v1 -> v1.install((req, res, chain) -> {
        order.add("v1");
        chain.next(req, res);
      }).get("/users", (_, res) -> {
        order.add("handler");
        res.setStatus(200);
      })));
      web.start(PORT);

      send("GET", "/api/v1/users");
      assertEquals(order, java.util.List.of("root", "api", "v1", "handler"));
    }
  }

  @Test
  public void middleware_noMiddlewares_stillWorks() throws Exception {
    // Use case: With no middleware installed at all, a GET to a registered route still reaches the handler and returns
    // 200.
    try (var web = new Web()) {
      web.get("/test", (_, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/test");
      assertEquals(response.statusCode(), 200);
    }
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void middleware_nullEntry_throws() {
    // Use case: Passing a null middleware to install() throws IllegalArgumentException.
    new Web().install((Middleware) null);
  }

  @Test(expectedExceptions = IllegalArgumentException.class)
  public void middleware_nullRouteMiddleware_throws() {
    // Use case: Passing a null per-route middleware when registering a route throws IllegalArgumentException.
    new Web().get("/test", (_, _) -> {
    }, (Middleware) null);
  }

  @Test
  public void middleware_perRouteRunsAfterPrefix() throws Exception {
    // Use case: A route inside a prefix has its own middleware and the prefix has one installed. The prefix middleware
    // runs first: prefix, per-route, handler.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.prefix("/api", api -> {
        api.install((req, res, chain) -> {
          order.add("prefix");
          chain.next(req, res);
        });
        api.get("/users",
            (_, res) -> {
              order.add("handler");
              res.setStatus(200);
            },
            (req, res, chain) -> {
              order.add("per-route");
              chain.next(req, res);
            });
      });
      web.start(PORT);

      send("GET", "/api/users");
      assertEquals(order, java.util.List.of("prefix", "per-route", "handler"));
    }
  }

  @Test
  public void middleware_perRoute_runsOnlyForThatRoute() throws Exception {
    // Use case: A middleware is attached to the /a route only. It runs for /a and is skipped for /b: m, handler-a,
    // handler-b.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      Middleware m = (req, res, chain) -> {
        order.add("m");
        chain.next(req, res);
      };
      web.get("/a", (_, res) -> {
        order.add("handler-a");
        res.setStatus(200);
      }, m);
      web.get("/b", (_, res) -> {
        order.add("handler-b");
        res.setStatus(200);
      });
      web.start(PORT);

      send("GET", "/a");
      send("GET", "/b");

      assertEquals(order, java.util.List.of("m", "handler-a", "handler-b"));
    }
  }

  @Test
  public void middleware_prefix404_runsPrefixMiddlewares() throws Exception {
    // Use case: A request for /api/nothing is inside the /api prefix but matches no route. The response is 404 and the
    // /api middleware still runs.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.prefix("/api", api -> api.install((req, res, chain) -> {
        order.add("api-mw");
        chain.next(req, res);
      }));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/api/nothing");
      assertEquals(response.statusCode(), 404);
      assertEquals(order, java.util.List.of("api-mw"));
    }
  }

  @Test
  public void middleware_prefixBoundary_apixDoesNotMatchApiPrefix() throws Exception {
    // Use case: The /api prefix matches on a segment boundary. A request to /apix reaches its handler without running
    // the /api middleware.
    try (var web = new Web()) {
      var order = new java.util.ArrayList<String>();
      web.prefix("/api", api -> api.install((req, res, chain) -> {
        order.add("api-mw");
        chain.next(req, res);
      }));
      web.get("/apix", (_, res) -> {
        order.add("apix-handler");
        res.setStatus(200);
      });
      web.start(PORT);

      send("GET", "/apix");
      assertEquals(order, java.util.List.of("apix-handler"));
    }
  }

  @Test
  public void middleware_seesPathParameters() throws Exception {
    // Use case: A global middleware reads the id request attribute on a /users/{id} route. For /users/42 it sees 42, so
    // path parameters are set before middleware runs.
    try (var web = new Web()) {
      var captured = new java.util.ArrayList<String>();
      web.install((req, res, chain) -> {
        captured.add((String) req.getAttribute("id"));
        chain.next(req, res);
      });
      web.get("/users/{id}", (_, res) -> res.setStatus(200));
      web.start(PORT);

      send("GET", "/users/42");
      assertEquals(captured, java.util.List.of("42"));
    }
  }

  @Test
  public void middleware_shortCircuits_whenNextNotCalled() throws Exception {
    // Use case: A middleware sets 401 and never calls chain.next(). The handler doesn't run and the client gets the 401
    // instead of the handler's 200.
    try (var web = new Web()) {
      web.install((_, res, _) -> {
        res.setStatus(401);
        // Intentionally does not call chain.next()
      });
      web.get("/secured", (req, res) -> res.setStatus(200));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/secured");
      assertEquals(response.statusCode(), 401);
    }
  }
}
