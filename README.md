## Java web framework ![semver 2.0.0 compliant](http://img.shields.io/badge/semver-2.0.0-brightgreen.svg?style=flat-square) [![test](https://github.com/latte-java/web/actions/workflows/test.yml/badge.svg?branch=main)](https://github.com/latte-java/web/actions/workflows/test.yml)

### Latest versions

* Latest stable version: `0.14.2`

A simple, yet powerful, web framework for Java projects, built to work best with Latte. It runs on the [Latte HTTP server](https://github.com/latte-java/http), so every request is handled on a virtual thread with plain blocking I/O.

The full documentation is at https://lattejava.org/web/docs/.

## Installation

Scaffold a new project from the `web` template:

```bash
latte init web
```

Or add it to an existing Latte project's build file:

```groovy
dependency(id: "org.lattejava:web:0.14.2")
```

For Maven projects, add this dependency to `pom.xml`:

```xml
<dependency>
  <groupId>org.lattejava</groupId>
  <artifactId>web</artifactId>
  <version>0.14.2</version>
</dependency>
```

This library requires Java 25 or newer.

## Example usage

With Java 25 module imports and an instance `main` method, a working server is a few lines:

```java
import module org.lattejava.http;
import module org.lattejava.web;

void main() {
  new Web()
      .get("/", (req, res) -> res.getWriter().write("Hello, world!"))
      .start(8080);
}
```

Routes take path parameters and can be grouped under a prefix:

```java
import module org.lattejava.http;
import module org.lattejava.web;

void main() {
  new Web()
      .get("/health", (req, res) -> res.setStatus(200))
      .prefix("/api", api -> {
        api.get("/users/{id}", (req, res) -> {
          String id = (String) req.getAttribute("id");
          res.getWriter().write("User " + id);
        });
        api.post("/users", (req, res) -> res.setStatus(201));
      })
      .start(8080);
}
```

`start(port)` registers a JVM shutdown hook that closes the server on exit. `Web` implements `Closeable`, so you can also manage its lifetime with try-with-resources.

## Features

- Routing for `GET`, `POST`, `PUT`, `PATCH`, `DELETE` and `OPTIONS`, plus `route(...)` for any method. A path that matches no route gets a `404`, and a path that matches with the wrong method gets a `405` with an `Allow` header.
- Middleware installed on every request, on a prefix, or on a single route.
- OpenID Connect login, logout, token refresh and role checks through `OIDC`, for browser sessions and APIs.
- Middleware for security headers and CSP (`SecurityHeaders`, `CSP`), CSRF origin checks (`OriginChecks`), static files (`StaticResources`), exceptions (`ExceptionHandler`) and flash messages (`FlashMessages`).
- JTE templates through `JTETemplates`, a `Cookies` helper, localized text through `Messages`, and `RequestContext` for dependency injection.
- Test helpers in `org.lattejava.web.test`: `WebTest` drives requests against your application, `OIDCTestFixture` logs a user in, and JSON responses can be compared to golden files.

## Revoking refresh tokens on browser logout

Revocation is disabled by default. For a provider supporting [RFC 7009](https://www.rfc-editor.org/rfc/rfc7009), supply
its trusted HTTPS revocation endpoint and the same client configuration used for login.

```java
var revoker = RefreshTokenRevoker.rfc7009(config, URI.create("https://idp.example.com/oauth2/revoke"));
var browser = BrowserSettings.builder().refreshTokenRevoker(revoker).build();
web.install(OIDC.sessionEndpoints(config, browser));
```

For a provider-specific API, pass a lambda such as `tokens -> provider.revoke(tokens.refreshToken())`. The callback
receives the current request's unverified `Tokens`. Access and ID tokens can be missing or expired. Verify any claims
you rely on before using them to identify a session.

The logout path calls the revoker once per request with a nonblank refresh token, before clearing local cookies or
redirecting to the provider. The logout return path skips revocation. Set timeouts on custom calls since logout waits
for the callback. If it throws, logout continues and the refresh token may remain valid.

## Building with Latte

This project uses the Latte CLI. The [Latte Project website](https://lattejava.org) has detailed instructions on installing and using Latte. To install Java 25 and the CLI:

```bash
curl -fsSL https://lattejava.org/javaenv/install | bash
```

```bash
javaenv install 25
```

```bash
curl -fsSL https://lattejava.org/cli/install | bash
```

The OIDC tests run against a FusionAuth instance in Docker, on `http://localhost:9012`. Start it before running the tests:

```bash
cd src/test/fusionauth && docker compose up -d
```

Then build and test:

```bash
latte clean build          # Compile and JAR
latte test                 # Run all tests (TestNG)
latte test --test=RoutingTest   # Run a single test class
latte clean int            # Clean, build, test and publish to your local Latte repository
```

## Changelog

See [CHANGELOG.md](CHANGELOG.md).

## License

MIT. See [LICENSE](LICENSE).
