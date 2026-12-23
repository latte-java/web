/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module java.net.http;
import module org.lattejava.http;
import module org.lattejava.web;
import org.testng.annotations.*;

import static org.testng.Assert.*;

public class RefreshTokenRevokerTest {
  @DataProvider
  public Object[][] invalidEndpoints() {
    return new Object[][]{
        {null},
        {"http://localhost/revoke"},
        {"https:/revoke"},
        {"https://user@localhost/revoke"},
        {"https://localhost/revoke#fragment"}
    };
  }

  @Test(dataProvider = "invalidEndpoints")
  public void rejectInvalidEndpoint(String endpoint) {
    // Use case: Invalid or insecure endpoints fail during configuration before any credentials can be sent.
    URI uri = endpoint == null ? null : URI.create(endpoint);
    var e = expectThrows(IllegalArgumentException.class, () -> RefreshTokenRevoker.rfc7009(config(false), uri));
    assertEquals(e.getMessage(), "The revocation endpoint must be an HTTPS URL without user information or a fragment");
  }

  @Test
  public void revokeOverHTTPS() throws Exception {
    // Use case: The provider receives a form POST with client authentication and redirects never receive credentials.
    var store = createKeyStore();
    var certificate = store.getCertificate("localhost");
    var key = (PrivateKey) store.getKey("localhost", "changeit".toCharArray());
    var listener = new HTTPListenerConfiguration(InetAddress.getLoopbackAddress(), 0, certificate, key);
    var requests = new CopyOnWriteArrayList<Request>();
    var status = new AtomicInteger(200);

    // Capture requests at a TLS endpoint trusted only by this test's client.
    try (var client = HttpClient.newBuilder().sslContext(SecurityTools.clientContext(certificate)).build();
         var server = new HTTPServer().withListener(listener).withHandler((req, res) -> {
           requests.add(new Request(req.getMethod().toString(), req.getPath(), req.getHeader("Content-Type"),
               req.getHeader("Authorization"), new String(req.getBodyBytes(), StandardCharsets.UTF_8)));
           res.setStatus(status.get());
           res.setHeader("Location", "/elsewhere");
         }).start()) {
      URI endpoint = URI.create("https://localhost:" + server.getActualPort() + "/revoke");
      var tokens = new Tokens(null, "r+ &=/", null, null);
      var confidential = RefreshTokenRevoker.rfc7009(config(false), endpoint, client);
      var publicClient = RefreshTokenRevoker.rfc7009(config(true), endpoint, client);

      // Confidential clients encode each Basic credential separately. Public clients send only their identifier.
      confidential.revoke(tokens);
      publicClient.revoke(tokens);
      String form = "token=r%2B+%26%3D%2F&token_type_hint=refresh_token";
      String basic = "Basic " + Base64.getEncoder().encodeToString("id%3A%2B:s+%26".getBytes(StandardCharsets.UTF_8));
      assertEquals(requests, List.of(
          new Request("POST", "/revoke", "application/x-www-form-urlencoded", basic, form),
          new Request("POST", "/revoke", "application/x-www-form-urlencoded", null, form + "&client_id=id%3A%2B")));

      // A redirect is a failed revocation, even when the redirect targets the same host.
      status.set(307);
      var e = expectThrows(IOException.class, () -> confidential.revoke(tokens));
      assertEquals(e.getMessage(), "Refresh token revocation failed with status [307]");
      assertEquals(requests.size(), 3);
    }
  }

  @Test
  public void rejectRedirects() {
    // Use case: A custom client that could forward a refresh token to another origin is rejected.
    try (var client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
      var e = expectThrows(IllegalArgumentException.class,
          () -> RefreshTokenRevoker.rfc7009(config(false), URI.create("https://localhost/revoke"), client));
      assertEquals(e.getMessage(), "The revocation client must not follow redirects");
    }
  }

  private static OIDCConfig config(boolean publicClient) {
    URI uri = URI.create("https://localhost");
    return OIDCConfig.builder().authorizeEndpoint(uri).tokenEndpoint(uri).userinfoEndpoint(uri).jwksEndpoint(uri)
                     .clientId("id:+").clientSecret("s &").publicClient(publicClient).build();
  }

  private static KeyStore createKeyStore() throws Exception {
    Path directory = Files.createTempDirectory("revocation");
    Path file = directory.resolve("test.p12");
    try {
      String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
      var process = new ProcessBuilder(keytool, "-genkeypair", "-alias", "localhost", "-keyalg", "EC",
          "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-keystore", file.toString(), "-storepass", "changeit")
          .inheritIO().start();
      assertEquals(process.waitFor(), 0);
      return KeyStore.getInstance(file.toFile(), "changeit".toCharArray());
    } finally {
      Files.deleteIfExists(file);
      Files.delete(directory);
    }
  }

  private record Request(String method, String path, String contentType, String authorization, String body) {
  }
}
