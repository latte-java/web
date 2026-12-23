/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests.oidc;

import module java.base;
import module java.net.http;
import module org.lattejava.web;
import module org.lattejava.web.tests;
import module org.testng;

import static org.testng.Assert.*;

public class RefreshTokenRevokerTest extends BaseWebTest {
  @DataProvider
  public Object[][] clients() {
    return new Object[][]{{true}, {false}};
  }

  @DataProvider
  public Object[][] invalidEndpoints() {
    return new Object[][]{{null}, {"https:/revoke"}, {"https://user@localhost/revoke"}, {"https://localhost/revoke#fragment"}};
  }

  @Test(dataProvider = "clients")
  public void logoutRevokesRefreshCookie(boolean publicClient) throws Exception {
    // Use case: A logout POST revokes the refresh cookie with the configured client and finishes locally.
    var config = config(publicClient);
    var revoker = RefreshTokenRevoker.oauth(config, URI.create(BASE_URL + "/revoke"));
    var browser = BrowserSettings.builder().refreshTokenRevoker(revoker).build();
    var requests = new CopyOnWriteArrayList<Request>();

    // Capture the OAuth request on a loopback route served by the same application.
    try (var web = new Web(); var client = HttpClient.newHttpClient()) {
      web.install(OIDC.sessionEndpoints(config, browser));
      web.post("/revoke", (req, res) -> {
        requests.add(new Request(req.getHeader("Content-Type"), req.getHeader("Authorization"),
            new String(req.getBodyBytes(), StandardCharsets.UTF_8)));
        res.setStatus(200);
      });
      web.start(PORT);

      // Only the refresh cookie is present.
      var request = HttpRequest.newBuilder(URI.create(BASE_URL + "/logout"))
                               .header("Cookie", "refresh_token=r+&=/")
                               .POST(HttpRequest.BodyPublishers.noBody())
                               .build();
      var response = client.send(request, HttpResponse.BodyHandlers.discarding());
      assertEquals(response.statusCode(), 302);
      assertEquals(response.headers().firstValue("Location").orElseThrow(), "/");
      assertEquals(getCookie(response, "refresh_token").getMaxAge(), Long.valueOf(0L));

      // Confidential clients encode each Basic credential separately. Public clients send only their identifier.
      String form = "token=r%2B%26%3D%2F&token_type_hint=refresh_token";
      String basic = "Basic " + Base64.getEncoder().encodeToString("id%3A%2B:s+%26".getBytes(StandardCharsets.UTF_8));
      assertEquals(requests, List.of(new Request("application/x-www-form-urlencoded", publicClient ? null : basic,
          publicClient ? form + "&client_id=id%3A%2B" : form)));
    }
  }

  @Test
  public void rejectInsecureEndpoint() {
    // Use case: A remote endpoint must use HTTPS to protect the token and client credentials.
    var endpoint = URI.create("http://example.org/revoke");
    var e = expectThrows(IllegalArgumentException.class, () -> RefreshTokenRevoker.oauth(config(false), endpoint));
    assertEquals(e.getMessage(), "[revocationEndpoint] must use https (http:// is permitted only for localhost/127.0.0.1/::1): [" + endpoint + "]");
  }

  @Test(dataProvider = "invalidEndpoints")
  public void rejectInvalidEndpoint(String endpoint) {
    // Use case: Missing or malformed endpoints fail during configuration before credentials can be sent.
    URI uri = endpoint == null ? null : URI.create(endpoint);
    var e = expectThrows(IllegalArgumentException.class, () -> RefreshTokenRevoker.oauth(config(false), uri));
    assertEquals(e.getMessage(), "The revocation endpoint must be a URL without user information or a fragment");
  }

  @Test
  public void rejectMissingConfig() {
    // Use case: A trusted endpoint still requires client configuration.
    var endpoint = URI.create("https://example.org/revoke");
    var e = expectThrows(NullPointerException.class, () -> RefreshTokenRevoker.oauth(null, endpoint));
    assertEquals(e.getMessage(), "config");
  }

  @Test
  public void rejectRedirect() throws Exception {
    // Use case: A redirect fails revocation without forwarding the token to the target.
    var paths = new CopyOnWriteArrayList<String>();
    try (var web = new Web()) {
      web.post("/revoke", (req, res) -> {
        paths.add(req.getPath());
        res.sendRedirect("/elsewhere", 307);
      });
      web.post("/elsewhere", (req, res) -> paths.add(req.getPath()));
      web.start(PORT);

      var revoker = RefreshTokenRevoker.oauth(config(false), URI.create(BASE_URL + "/revoke"));
      var e = expectThrows(IOException.class, () -> revoker.revoke("refresh"));
      assertEquals(e.getMessage(), "Refresh token revocation failed with status [307]");
      assertEquals(paths, List.of("/revoke"));
    }
  }

  @Test(timeOut = 30000)
  public void stalledProvider() throws Exception {
    // Use case: A provider that accepts connections without answering cannot stall revocation indefinitely.
    try (var socket = new ServerSocket(0)) {
      var endpoint = URI.create("http://localhost:" + socket.getLocalPort() + "/revoke");
      var revoker = RefreshTokenRevoker.oauth(config(false), endpoint);
      assertThrows(HttpTimeoutException.class, () -> revoker.revoke("refresh"));
    }
  }

  private static OIDCConfig config(boolean publicClient) {
    URI uri = URI.create("https://localhost");
    return OIDCConfig.builder().authorizeEndpoint(uri).tokenEndpoint(uri).userinfoEndpoint(uri).jwksEndpoint(uri)
                     .clientId("id:+").clientSecret(publicClient ? null : "s &").publicClient(publicClient).build();
  }

  private record Request(String contentType, String authorization, String body) {
  }
}
