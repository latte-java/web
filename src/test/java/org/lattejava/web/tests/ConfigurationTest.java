/*
 * Copyright (c) 2025-2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.tests;

import module java.base;
import module org.testng;
import java.nio.file.Files;

import org.lattejava.web.Configuration;

import static org.testng.Assert.*;

/**
 * Tests the Configuration class against the properties files under {@code src/test/projects/configuration}.
 */
public class ConfigurationTest {
  private static final Path PROJECT_DIR = Path.of("src/test/projects/configuration");
  private static final Path APP = PROJECT_DIR.resolve("app.properties");
  private static final Path FIRST = PROJECT_DIR.resolve("first.properties");
  private static final Path SECOND = PROJECT_DIR.resolve("second.properties");

  @Test
  public void constructorWithFileAndRequiredSettings() {
    // Use case: A required setting that is present in the properties file satisfies the constructor's check.
    // Construction succeeds and get() returns the file's value.
    var config = new Configuration(List.of("config-test.required.in-file"), APP);
    assertEquals(config.get("config-test.required.in-file"), "ok");
  }

  @Test
  public void constructorWithRequiredSettingsErrorMessageListsMissing() {
    // Use case: Two required settings are absent from every source. The IllegalStateException message names both
    // missing keys.
    try {
      new Configuration(List.of("config-test.required.absent.one", "config-test.required.absent.two"));
      fail("Expected IllegalStateException");
    } catch (IllegalStateException e) {
      assertTrue(e.getMessage().contains("config-test.required.absent.one"), "Message should list first missing key: " + e.getMessage());
      assertTrue(e.getMessage().contains("config-test.required.absent.two"), "Message should list second missing key: " + e.getMessage());
    }
  }

  @Test
  public void constructorWithRequiredSettingsOnly() {
    // Use case: No files are given and the required setting comes from a system property. Construction succeeds and
    // get() returns the property's value.
    String key = "config-test.required.from-sysprop";
    System.setProperty(key, "ok");
    try {
      var config = new Configuration(List.of(key));
      assertEquals(config.get(key), "ok");
    } finally {
      System.clearProperty(key);
    }
  }

  @Test(expectedExceptions = IllegalStateException.class)
  public void constructorWithRequiredSettingsThrowsWhenMissing() {
    // Use case: Required settings that no source provides make the constructor throw IllegalStateException.
    new Configuration(List.of("config-test.required.absent.one", "config-test.required.absent.two"));
  }

  @Test
  public void constructorIgnoresNonExistentFile() {
    // Use case: A properties file path that does not exist is skipped silently. Construction succeeds and a lookup
    // returns null.
    Path missing = PROJECT_DIR.resolve("does-not-exist.properties");
    assertFalse(Files.exists(missing), "Test assumes the file does not exist");
    var config = new Configuration(missing);
    assertNull(config.get("config-test.missing.from-absent-file"));
  }

  @Test
  public void constructorReadsExistingFileAroundNonExistentFile() {
    // Use case: A missing file listed ahead of a real one does not stop loading. The value from the existing file is
    // still returned.
    Path missing = PROJECT_DIR.resolve("does-not-exist.properties");
    assertFalse(Files.exists(missing), "Test assumes the file does not exist");
    var config = new Configuration(missing, APP);
    assertEquals(config.get("config-test.present.value"), "here");
  }

  @Test
  public void getBigDecimalParsesValue() {
    // Use case: A system property holds a decimal string with more digits than a double can carry. getBigDecimal()
    // returns the exact BigDecimal.
    String key = "config-test.big-decimal";
    System.setProperty(key, "3.14159265358979323846");
    try {
      var config = new Configuration();
      assertEquals(config.getBigDecimal(key), new BigDecimal("3.14159265358979323846"));
    } finally {
      System.clearProperty(key);
    }
  }

  @Test
  public void getBigDecimalReturnsDefaultWhenMissing() {
    // Use case: getBigDecimal() with a default returns that default when no source has the key.
    var config = new Configuration();
    assertEquals(config.getBigDecimal("config-test.missing.bd", new BigDecimal("42.5")), new BigDecimal("42.5"));
  }

  @Test
  public void getBigDecimalReturnsNullWhenMissing() {
    // Use case: getBigDecimal() without a default returns null when no source has the key.
    var config = new Configuration();
    assertNull(config.getBigDecimal("config-test.missing.bd"));
  }

  @Test
  public void getBigIntegerParsesValue() {
    // Use case: A system property holds an integer string too large for a long. getBigInteger() returns the exact
    // BigInteger.
    String key = "config-test.big-integer";
    System.setProperty(key, "12345678901234567890");
    try {
      var config = new Configuration();
      assertEquals(config.getBigInteger(key), new BigInteger("12345678901234567890"));
    } finally {
      System.clearProperty(key);
    }
  }

  @Test
  public void getBigIntegerReturnsDefaultWhenMissing() {
    // Use case: getBigInteger() with a default returns that default when no source has the key.
    var config = new Configuration();
    assertEquals(config.getBigInteger("config-test.missing.bi", BigInteger.valueOf(99)), BigInteger.valueOf(99));
  }

  @Test
  public void getBigIntegerReturnsNullWhenMissing() {
    // Use case: getBigInteger() without a default returns null when no source has the key.
    var config = new Configuration();
    assertNull(config.getBigInteger("config-test.missing.bi"));
  }

  @Test
  public void getBooleanParsesTrue() {
    // Use case: A system property set to "true" comes back from getBoolean() as Boolean.TRUE.
    String key = "config-test.bool-true";
    System.setProperty(key, "true");
    try {
      var config = new Configuration();
      assertEquals(config.getBoolean(key), Boolean.TRUE);
    } finally {
      System.clearProperty(key);
    }
  }

  @Test
  public void getBooleanReturnsDefaultWhenMissing() {
    // Use case: getBoolean() with a default returns that default when no source has the key, for both a true and a
    // false default.
    var config = new Configuration();
    assertTrue(config.getBoolean("config-test.missing.bool", true));
    assertFalse(config.getBoolean("config-test.missing.bool", false));
  }

  @Test
  public void getBooleanReturnsNullWhenMissing() {
    // Use case: getBoolean() without a default returns null when no source has the key.
    var config = new Configuration();
    assertNull(config.getBoolean("config-test.missing.bool"));
  }

  @Test
  public void getEnvVarOverridesSystemProperty() {
    // Use case: PATH exists as an environment variable and is also set as a system property. get("PATH") returns the
    // environment value because environment variables take precedence over system properties.
    String envValue = System.getenv("PATH");
    assertNotNull(envValue, "Test assumes PATH env var is set");
    System.setProperty("PATH", "from-sysprop");
    try {
      var config = new Configuration();
      assertEquals(config.get("PATH"), envValue);
    } finally {
      System.clearProperty("PATH");
    }
  }

  @Test
  public void getIntegerParsesValue() {
    // Use case: A system property set to "42" comes back from getInteger() as the Integer 42.
    String key = "config-test.int";
    System.setProperty(key, "42");
    try {
      var config = new Configuration();
      assertEquals(config.getInteger(key), Integer.valueOf(42));
    } finally {
      System.clearProperty(key);
    }
  }

  @Test
  public void getIntegerReturnsDefaultWhenMissing() {
    // Use case: getInteger() with a default returns that default when no source has the key.
    var config = new Configuration();
    assertEquals(config.getInteger("config-test.missing.int", 99), 99);
  }

  @Test
  public void getIntegerReturnsNullWhenMissing() {
    // Use case: getInteger() without a default returns null when no source has the key.
    var config = new Configuration();
    assertNull(config.getInteger("config-test.missing.int"));
  }

  @Test
  public void getReadsFromEnvVarLiteralName() {
    // Use case: A key that exactly matches an environment variable name (PATH) resolves to that variable's value.
    String envValue = System.getenv("PATH");
    assertNotNull(envValue, "Test assumes PATH env var is set");
    var config = new Configuration();
    assertEquals(config.get("PATH"), envValue);
  }

  @Test
  public void getReadsFromEnvVarNormalizedName() {
    // Use case: The key "path" has no environment variable of its own. The lookup falls back to the normalized,
    // upper-cased name PATH and returns that variable's value.
    String envValue = System.getenv("PATH");
    assertNotNull(envValue, "Test assumes PATH env var is set");
    assertNull(System.getenv("path"), "Test assumes [path] is not a separate env var (case-sensitive systems)");
    var config = new Configuration();
    assertEquals(config.get("path"), envValue);
  }

  @Test
  public void getReadsFromMultipleFilesEarlierWins() {
    // Use case: A key defined in both properties files resolves to the value from the file listed first.
    var config = new Configuration(FIRST, SECOND);
    assertEquals(config.get("config-test.multi.shared"), "from-first");
  }

  @Test
  public void getReadsFromMultipleFilesFallsThroughToLater() {
    // Use case: Each of two properties files defines a key the other lacks. Both keys resolve, so a key missing from
    // the first file is found in the second.
    var config = new Configuration(FIRST, SECOND);
    assertEquals(config.get("config-test.multi.only-first"), "from-first");
    assertEquals(config.get("config-test.multi.only-second"), "from-second");
  }

  @Test
  public void getReadsFromPropertiesFile() {
    // Use case: A key defined in the properties file passed to the constructor is returned by get().
    var config = new Configuration(APP);
    assertEquals(config.get("my-app.some-setting"), "from-file");
  }

  @Test
  public void getReadsFromSystemProperty() {
    // Use case: With no files loaded, a key set as a system property is returned by get().
    String key = "config-test.sysprop-only";
    System.setProperty(key, "from-sysprop");
    try {
      var config = new Configuration();
      assertEquals(config.get(key), "from-sysprop");
    } finally {
      System.clearProperty(key);
    }
  }

  @Test
  public void getReturnsDefaultWhenMissing() {
    // Use case: get() with a default returns that default when no source has the key.
    var config = new Configuration();
    assertEquals(config.get("config-test.missing", "fallback"), "fallback");
  }

  @Test
  public void getReturnsNullWhenNotFound() {
    // Use case: get() without a default returns null when no source has the key.
    var config = new Configuration();
    assertNull(config.get("does.not.exist.anywhere.config.test"));
  }

  @Test
  public void getSystemPropertyOverridesFile() {
    // Use case: The same key is set as a system property and defined in the properties file. get() returns the system
    // property's value because system properties take precedence over files.
    String key = "config-test.precedence-sysprop-vs-file";
    System.setProperty(key, "from-sysprop");
    try {
      var config = new Configuration(APP);
      assertEquals(config.get(key), "from-sysprop");
    } finally {
      System.clearProperty(key);
    }
  }
}
