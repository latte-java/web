/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.jte;

import module java.base;
import module java.net.http;
import module org.lattejava.web;
import module org.lattejava.web.tests;
import module org.testng;

import static org.testng.Assert.*;

@Test
public class JTETemplatesTest extends BaseWebTest {
  @Test
  public void multipleModels() throws Exception {
    // Use case: html(req, res, Map) is given no template name, so the request path / resolves to index.jte. Each map
    // entry becomes a template parameter and the body is "Template model=One model2=Two".
    try (var web = new Web()) {
      var templates = new JTETemplates(Path.of("src/test/jte"));
      var model = new Model("One");
      var model2 = new Model("Two");
      web.get("/", (req, res) -> templates.html(req, res,
              Map.of(
                  "model1", model,
                  "model2", model2
              )
          )
      );
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/");
      assertEquals(response.body(), "Template model=One model2=Two");
    }
  }

  @Test
  public void namedTemplate_multipleModels() throws Exception {
    // Use case: html() with an explicit template name renders named-template.jte regardless of the request path. Each
    // map entry becomes a template parameter and the body is "Template model1=One model2=Two".
    try (var web = new Web()) {
      var templates = new JTETemplates(Path.of("src/test/jte"));
      var model = new Model("One");
      var model2 = new Model("Two");
      web.get("/", (req, res) -> templates.html("named-template.jte", req, res,
              Map.of(
                  "model1", model,
                  "model2", model2
              )
          )
      );
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/");
      assertEquals(response.body(), "Template model1=One model2=Two");
    }
  }

  @Test
  public void namedTemplate_singleModel() throws Exception {
    // Use case: html() with an explicit template name and a single object renders named-template.jte with that object
    // as the [model] parameter. The body is "Template with model=Test".
    try (var web = new Web()) {
      var templates = new JTETemplates(Path.of("src/test/jte"));
      var model = new Model("Test");
      web.get("/", (req, res) -> templates.html("named-template.jte", req, res, model));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/");
      assertEquals(response.body(), "Template with model=Test");
    }
  }

  @Test
  public void noModel() throws Exception {
    // Use case: templates::html is used directly as the handler. The request path / resolves to index.jte, rendered
    // with no parameters, and the body is "Template".
    try (var web = new Web()) {
      var templates = new JTETemplates(Path.of("src/test/jte"));
      web.get("/", templates::html);
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/");
      assertEquals(response.body(), "Template");
    }
  }

  @Test
  public void render_multipleModels() {
    // Use case: render() with a template name and a map returns the output as a String with no request or response
    // involved. Each map entry becomes a template parameter: "Template model1=One model2=Two".
    var templates = new JTETemplates(Path.of("src/test/jte"));
    var model1 = new Model("One");
    var model2 = new Model("Two");
    String result = templates.render("named-template.jte",
        Map.of(
            "model1", model1,
            "model2", model2
        )
    );
    assertEquals(result, "Template model1=One model2=Two");
  }

  @Test
  public void render_noModel() {
    // Use case: render() with only a template name renders index.jte with no parameters and returns "Template".
    var templates = new JTETemplates(Path.of("src/test/jte"));
    String result = templates.render("index.jte");
    assertEquals(result, "Template");
  }

  @Test
  public void render_singleModel() {
    // Use case: render() with a template name and a single object passes it as the [model] parameter and returns
    // "Template with model=Test".
    var templates = new JTETemplates(Path.of("src/test/jte"));
    var model = new Model("Test");
    String result = templates.render("named-template.jte", model);
    assertEquals(result, "Template with model=Test");
  }

  @Test
  public void singleModel() throws Exception {
    // Use case: html(req, res, model) is given no template name, so the request path / resolves to index.jte. The
    // object is passed as the [model] parameter and the body is "Template with model=Test".
    try (var web = new Web()) {
      var templates = new JTETemplates(Path.of("src/test/jte"));
      var model = new Model("Test");
      web.get("/", (req, res) -> templates.html(req, res, model));
      web.start(PORT);

      HttpResponse<String> response = send("GET", "/");
      assertEquals(response.body(), "Template with model=Test");
    }
  }

  public record Model(String name) {
  }
}
