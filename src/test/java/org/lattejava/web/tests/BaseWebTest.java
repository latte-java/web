/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests;

import module java.base;
import module java.net.http;
import module org.lattejava.http;

public abstract class BaseWebTest {
  public static final int PORT = 8081;

  public static final String BASE_URL = "http://localhost:" + PORT;

  // Starting and stopping servers and building bean scopes logs at INFO. Held in a field because the JDK only keeps a
  // weak reference to a logger.
  private static final List<java.util.logging.Logger> LIBRARY_LOGGERS = List.of(
      java.util.logging.Logger.getLogger("io.avaje.inject"),
      java.util.logging.Logger.getLogger("org.lattejava")
  );

  static {
    LIBRARY_LOGGERS.forEach(logger -> logger.setLevel(java.util.logging.Level.WARNING));
  }

  public static HttpResponse<String> get(String path, String cookieHeader) throws Exception {
    try (HttpClient client = HttpClient.newBuilder()
                                       .followRedirects(HttpClient.Redirect.NEVER)
                                       .build()) {
      HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(BASE_URL + path)).GET();
      if (cookieHeader != null) {
        req.header("Cookie", cookieHeader);
      }
      return client.send(req.build(), HttpResponse.BodyHandlers.ofString());
    }
  }

  public static Cookie getCookie(HttpResponse<?> res, String name) {
    String prefix = name + "=";
    return res.headers()
              .allValues("Set-Cookie")
              .stream()
              .filter(h -> h.startsWith(prefix))
              .map(Cookie::fromResponseHeader)
              .findFirst()
              .orElse(null);
  }

  public static Map<String, String> parseQuery(String query) {
    Map<String, String> out = new LinkedHashMap<>();
    for (String pair : query.split("&")) {
      int eq = pair.indexOf('=');
      String k = eq >= 0 ? pair.substring(0, eq) : pair;
      String v = eq >= 0 ? pair.substring(eq + 1) : "";
      out.put(URLDecoder.decode(k, StandardCharsets.UTF_8),
          URLDecoder.decode(v, StandardCharsets.UTF_8));
    }
    return out;
  }

  protected HttpResponse<String> send(String method, String path) throws Exception {
    HttpRequest request = HttpRequest.newBuilder()
                                     .uri(URI.create(BASE_URL + path))
                                     .method(method, HttpRequest.BodyPublishers.noBody())
                                     .build();
    return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
  }

  protected HttpResponse<String> sendWithBody(String method, String path, String body) throws Exception {
    HttpRequest request = HttpRequest.newBuilder()
                                     .uri(URI.create(BASE_URL + path))
                                     .method(method, HttpRequest.BodyPublishers.ofString(body))
                                     .build();
    return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
  }
}
