/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests;

import module java.base;
import module org.lattejava.http;
import module org.lattejava.web;
import module org.testng;

import java.nio.file.Files;
import java.util.Objects;

import static org.testng.Assert.*;

/**
 * Tests the Messages lookup helper against the properties files under {@code src/test/projects/message-bundles/web}.
 *
 * @author Brian Pontarelli
 */
public class MessagesTest extends BaseWebTest {
  private static final Path WEB_DIR = Path.of("src/test/projects/message-bundles/web");

  private static Object argument(String value) {
    try {
      return Double.parseDouble(value);
    } catch (NumberFormatException e) {
      return value;
    }
  }

  private static void respond(HTTPResponse res, String body) throws IOException {
    res.setStatus(200);
    res.setContentType("text/plain; charset=utf-8");
    res.getWriter().write(body);
    res.getWriter().flush();
  }

  @Test
  public void constructor_explicitLocaleOverridesRequest() {
    // Use case: The request asks for English with Accept-Language, but the handler builds Messages with an explicit
    // German locale. The lookup uses the explicit locale and returns "Speichern".
    try (var web = new Web()) {
      web.baseDir(WEB_DIR)
         .get("/admin/users/edit", (req, res) -> respond(res, new Messages(req, Locale.GERMAN).get("save")))
         .start(PORT);

      new WebTest(PORT).withHeader("Accept-Language", "en")
                       .get("/admin/users/edit")
                       .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Speichern"));
    }
  }

  @Test
  public void constructor_rejectsNulls() {
    // Use case: Every Messages constructor throws NullPointerException when its request, path, directory or locale
    // argument is null. The handler runs all the checks and then returns 200.
    try (var web = new Web()) {
      web.baseDir(WEB_DIR)
         .get("/", (req, res) -> {
           assertThrows(NullPointerException.class, () -> new Messages((HTTPRequest) null));
           assertThrows(NullPointerException.class, () -> new Messages(req, null));
           assertThrows(NullPointerException.class, () -> new Messages((String) null));
           assertThrows(NullPointerException.class, () -> new Messages((String) null, null));
           assertThrows(NullPointerException.class, () -> new Messages((Path) null, null));
           assertThrows(NullPointerException.class, () -> new Messages(null, null, null));
           res.setStatus(200);
         })
         .start(PORT);

      new WebTest(PORT).get("/")
                       .assertStatus(200);
    }
  }

  @Test
  public void constructor_withoutRequest() {
    // Use case: Messages built from a directory, a path and a locale, with no request, follows the same lookup rules as
    // a request: the locale chain within a level, then the parent levels. find, has, locale, the default-locale form, a
    // missing directory and null arguments are covered as well.
    assertEquals(new Messages(WEB_DIR, "/admin/users/edit", Locale.ENGLISH).get("save"), "Save");
    assertEquals(new Messages(WEB_DIR, "/admin/users/edit", Locale.GERMAN).get("save"), "Speichern");
    assertEquals(new Messages(WEB_DIR, "/admin/users/edit", Locale.GERMANY).get("save"), "Speichern (DE)");
    assertEquals(new Messages(WEB_DIR, "/admin/users/edit", Locale.GERMANY).get("title"), "Edit User");
    assertEquals(new Messages(WEB_DIR, "/admin/users/edit", Locale.GERMANY).get("shared"), "admin-de");
    assertEquals(new Messages(WEB_DIR, "/admin/users/", Locale.ENGLISH).get("title"), "Users");
    assertEquals(new Messages(WEB_DIR, "/admin/users", Locale.ENGLISH).get("title"), "Admin");
    assertEquals(new Messages(WEB_DIR, "/", Locale.US).get("greeting", "Brian"), "Hello Brian");
    assertEquals(new Messages(WEB_DIR, "/", Locale.GERMANY).get("count", 1234.5), "Total 1.234,5");

    // find, has, and locale
    Messages messages = new Messages(WEB_DIR, "/admin/users/edit", Locale.GERMAN);
    assertNull(messages.find("nope"));
    assertTrue(messages.has("save"));
    assertFalse(messages.has("nope"));
    assertEquals(messages.locale(), Locale.GERMAN);
    assertThrows(MissingMessageException.class, () -> messages.get("nope"));

    // The two-argument form uses the JVM default locale
    Messages defaulted = new Messages(WEB_DIR, "/admin/users/edit");
    assertEquals(defaulted.locale(), Locale.getDefault());
    assertEquals(defaulted.get("save"), new Messages(WEB_DIR, "/admin/users/edit", Locale.getDefault()).get("save"));

    // A missing directory defines nothing
    assertNull(new Messages(WEB_DIR.resolve("nowhere"), "/", Locale.ENGLISH).find("title"));

    // Nulls
    assertThrows(NullPointerException.class, () -> new Messages(null, "/", Locale.ENGLISH));
    assertThrows(NullPointerException.class, () -> new Messages(WEB_DIR, null, Locale.ENGLISH));
    assertThrows(NullPointerException.class, () -> new Messages(WEB_DIR, "/", null));
    assertThrows(NullPointerException.class, () -> new Messages(WEB_DIR, null));
  }

  @Test
  public void constructor_withoutRequestMatchesServer() {
    // Use case: A test builds Messages straight from the files to get its expected text. The server's body and X-Title
    // header for a German request equal the German lookup, and a request with no Accept-Language equals the
    // default-locale lookup and reports the same locale in X-Locale.
    try (var _ = messagesServer()) {
      // The intended use: fetch the expected text from the files and compare it to what the server rendered
      Messages german = new Messages(WEB_DIR, "/admin/users/edit", Locale.GERMAN);
      Messages defaulted = new Messages(WEB_DIR, "/admin/users/edit");
      var tester = new WebTest(PORT);
      tester.withHeader("Accept-Language", "de")
            .withHeader("X-Key", "save")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo(german.get("save")))
            .assertHeader("X-Title", german.get("title"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "save")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo(defaulted.get("save")))
            .assertHeader("X-Locale", defaulted.locale().toString());
    }
  }

  @Test
  public void find_missingReturnsNull() {
    // Use case: find returns null for a key that is defined nowhere (the body is "null") and the value "Home" for a key
    // that is defined.
    try (var _ = messagesServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Key", "nope")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("null"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Home"));
    }
  }

  @Test
  public void get_argumentsFormatWithMessageFormat() {
    // Use case: Arguments are formatted with MessageFormat in the request's locale. en-US gives "Hello Brian" and
    // "Total 1,234.5", and de-DE gives "Hallo Brian" and "Total 1.234,5".
    try (var _ = messagesServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("Accept-Language", "en-US")
            .withHeader("X-Key", "greeting")
            .withHeader("X-Args", "Brian")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Hello Brian"))
            .reset(ResetItem.Request);
      tester.withHeader("Accept-Language", "en-US")
            .withHeader("X-Key", "count")
            .withHeader("X-Args", "1234.5")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Total 1,234.5"))
            .reset(ResetItem.Request);
      tester.withHeader("Accept-Language", "de-DE")
            .withHeader("X-Key", "greeting")
            .withHeader("X-Args", "Brian")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Hallo Brian"))
            .reset(ResetItem.Request);
      tester.withHeader("Accept-Language", "de-DE")
            .withHeader("X-Key", "count")
            .withHeader("X-Args", "1234.5")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Total 1.234,5"));
    }
  }

  @Test
  public void get_emptyValueIsDefined() {
    // Use case: A key whose value is empty still counts as defined. find returns an empty string for it and has returns
    // true.
    try (var _ = messagesServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Key", "empty")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), StringBodyAsserter::isEmpty)
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "empty")
            .withHeader("X-Mode", "has")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("true"));
    }
  }

  @Test
  public void get_localeChainWithinEachLevel() {
    // Use case: Within one path level the lookup walks the locale chain. en gets "Save", de gets "Speichern", de-DE
    // gets "Speichern (DE)", de-AT falls back to de, and "fr, de;q=0.5" resolves to French and gets the root "Save". A
    // nearer level's root file wins over a farther level's German file, and a parent's German file wins over that
    // parent's root file.
    try (var _ = messagesServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("Accept-Language", "en")
            .withHeader("X-Key", "save")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Save"))
            .reset(ResetItem.Request);
      tester.withHeader("Accept-Language", "de")
            .withHeader("X-Key", "save")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Speichern"))
            .reset(ResetItem.Request);
      tester.withHeader("Accept-Language", "de-DE")
            .withHeader("X-Key", "save")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Speichern (DE)"))
            .reset(ResetItem.Request);
      tester.withHeader("Accept-Language", "de-AT")
            .withHeader("X-Key", "save")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Speichern"))
            .reset(ResetItem.Request);
      tester.withHeader("Accept-Language", "fr, de;q=0.5")
            .withHeader("X-Key", "save")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Save"))
            .reset(ResetItem.Request);

      // The leaf's root file beats the site's German file
      tester.withHeader("Accept-Language", "de-DE")
            .withHeader("X-Key", "title")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Edit User"))
            .reset(ResetItem.Request);

      // A German parent beats that parent's root file
      tester.withHeader("Accept-Language", "de-DE")
            .withHeader("X-Key", "shared")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("admin-de"))
            .reset(ResetItem.Request);
      tester.withHeader("Accept-Language", "en")
            .withHeader("X-Key", "shared")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("admin"));
    }
  }

  @Test
  public void get_missingThrows() {
    // Use case: get on a key that is defined nowhere throws MissingMessageException. The exception carries the key, and
    // its message names the key, the request path and the locale in brackets.
    try (var _ = messagesServer()) {
      new WebTest(PORT).withHeader("Accept-Language", "en-US")
                       .withHeader("X-Key", "nope")
                       .withHeader("X-Mode", "get")
                       .get("/admin/users/edit")
                       .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo(
                           "missing:nope:No message for key [nope] under path [/admin/users/edit] for locale [en_US]"));
    }
  }

  @Test
  public void get_noArgumentsReturnsVerbatim() {
    // Use case: With no arguments the value skips MessageFormat and comes back exactly as written. An apostrophe, curly
    // braces and UTF-8 characters are all returned unchanged.
    try (var _ = messagesServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Key", "apostrophe")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Don't panic"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "braces")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Use {curly} braces"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "utf8")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Grüße ✓"));
    }
  }

  @Test
  public void get_pathHierarchy() {
    // Use case: The request path selects the bundle. A path with no trailing slash uses the file named for its last
    // segment when one exists and otherwise the index of its directory, and a trailing slash selects that directory's
    // index, falling back to the nearest parent that has one. Keys missing at the leaf fall through to the parent
    // levels up to the root.
    try (var _ = messagesServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Key", "title")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Home"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/other")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Home"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Home"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Admin"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin/other")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Admin"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin/users")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Admin"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin/users/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Users"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin/users/new")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Users"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Edit User"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin/users/edit/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Users"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "title")
            .get("/admin/users/index")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Users"))
            .reset(ResetItem.Request);

      // Keys fall through to the parents
      tester.withHeader("X-Key", "shared")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("admin"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "greeting")
            .withHeader("X-Args", "Brian")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Hello Brian"));
    }
  }

  @Test
  public void get_pathTraversalStaysInsideDirectory() {
    // Use case: secret.properties sits in the base directory, outside the messages directory. A request path with an
    // encoded ../ cannot reach it, and the title resolves to the root "Home".
    try (var _ = messagesServer()) {
      new WebTest(PORT).withHeader("X-Key", "title")
                       .get("/%2e%2e/secret")
                       .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Home"));
    }
  }

  @Test
  public void has() {
    // Use case: has returns true for a key defined at the request's path and false when the key is defined only at a
    // deeper level than the request path.
    try (var _ = messagesServer()) {
      var tester = new WebTest(PORT);
      tester.withHeader("X-Key", "save")
            .withHeader("X-Mode", "has")
            .get("/admin/users/edit")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("true"))
            .reset(ResetItem.Request);
      tester.withHeader("X-Key", "save")
            .withHeader("X-Mode", "has")
            .get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("false"));
    }
  }

  @Test
  public void jte() {
    // Use case: A JTE template looks up messages for the current request. A German request renders the German title and
    // greeting, with the greeting's argument HTML-escaped.
    try (var web = new Web()) {
      var templates = new JTETemplates(WEB_DIR.resolve("templates"));
      web.baseDir(WEB_DIR)
         .get("/", (req, res) -> templates.html("messages.jte", req, res, Map.of()))
         .start(PORT);

      new WebTest(PORT).withHeader("Accept-Language", "de")
                       .get("/")
                       .assertBodyAs(new StringBodyAsserter(),
                           s -> s.equalTo("<h1>Startseite</h1><p>Hallo &lt;Brian&gt;</p>\n"));
    }
  }

  @Test
  public void middleware() {
    // Use case: A global middleware builds Messages from the request before the route runs. For a German request to
    // /admin/users/edit the response is 200 with X-Title "Edit User" and X-Locale de.
    try (var _ = messagesServer()) {
      new WebTest(PORT).withHeader("Accept-Language", "de")
                       .withHeader("X-Key", "title")
                       .get("/admin/users/edit")
                       .assertStatus(200)
                       .assertHeader("X-Title", "Edit User")
                       .assertHeader("X-Locale", "de");
    }
  }

  @Test
  public void missingDirectory() {
    // Use case: The base directory does not exist, so there are no message files at all. has returns false and find
    // returns null, and nothing throws.
    try (var web = new Web()) {
      web.baseDir(WEB_DIR.resolve("nowhere"))
         .get("/", (req, res) -> {
           Messages messages = new Messages(req);
           respond(res, messages.has("title") + ":" + messages.find("title"));
         })
         .start(PORT);

      new WebTest(PORT).get("/")
                       .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("false:null"));
    }
  }

  @Test
  public void reload() throws IOException {
    // Use case: Message files are re-read when they change on disk while the server is running. A newer modified time
    // with the same size, a different size, a deleted file (find returns null) and a recreated file are each picked up
    // on the next request.
    Path baseDir = Files.createTempDirectory("messages");
    try (var web = new Web()) {
      Path file = baseDir.resolve(Messages.DIRECTORY).resolve("index.properties");
      Files.createDirectories(file.getParent());
      Files.writeString(file, "title=One\n");

      web.baseDir(baseDir)
         .get("/", (req, res) -> respond(res, String.valueOf(new Messages(req).find("title"))))
         .start(PORT);

      var tester = new WebTest(PORT);
      tester.get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("One"))
            .reset(ResetItem.Request);

      // Same size, newer time
      Files.writeString(file, "title=Two\n");
      Files.setLastModifiedTime(file, FileTime.from(Instant.now().plusSeconds(5)));
      tester.get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Two"))
            .reset(ResetItem.Request);

      // Different size
      Files.writeString(file, "title=Three\n");
      tester.get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Three"))
            .reset(ResetItem.Request);

      // Deleted
      Files.delete(file);
      tester.get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("null"))
            .reset(ResetItem.Request);

      // Recreated
      Files.writeString(file, "title=Four\n");
      tester.get("/")
            .assertBodyAs(new StringBodyAsserter(), s -> s.equalTo("Four"));
    } finally {
      try (var paths = Files.walk(baseDir)) {
        paths.sorted(Comparator.reverseOrder()).forEach(path -> {
          try {
            Files.delete(path);
          } catch (IOException e) {
            throw new UncheckedIOException(e);
          }
        });
      }
    }
  }

  /**
   * Builds a Web whose base directory is the message-bundles project. A global middleware proves middleware access by
   * echoing the page title and locale as headers. A missing handler answers any path by looking up the key in the
   * {@code X-Key} header and writing the result as the body. {@code X-Args} supplies comma-separated MessageFormat
   * arguments (numeric values are passed as numbers) and {@code X-Mode} selects {@code find} (the default),
   * {@code get}, or {@code has}.
   */
  private Web messagesServer() {
    return new Web().baseDir(WEB_DIR)
                    .install((req, res, chain) -> {
                      Messages messages = new Messages(req);
                      res.setHeader("X-Title", messages.get("title"));
                      res.setHeader("X-Locale", messages.locale().toString());
                      chain.next(req, res);
                    })
                    .missingHandler((req, res) -> {
                      Messages messages = new Messages(req);
                      String key = req.getHeader("X-Key");
                      String argsHeader = req.getHeader("X-Args");
                      Object[] args = argsHeader == null
                          ? new Object[0]
                          : Arrays.stream(argsHeader.split(",")).map(MessagesTest::argument).toArray();
                      String mode = Objects.requireNonNullElse(req.getHeader("X-Mode"), "find");
                      String result;
                      try {
                        result = switch (mode) {
                          case "get" -> messages.get(key, args);
                          case "has" -> String.valueOf(messages.has(key));
                          default -> String.valueOf(messages.find(key, args));
                        };
                      } catch (MissingMessageException e) {
                        result = "missing:" + e.key() + ":" + e.getMessage();
                      }
                      respond(res, result);
                    })
                    .start(PORT);
  }
}
