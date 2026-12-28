/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.benchmark;

import module java.sql;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.avaje.inject.Bean;
import io.avaje.inject.Factory;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;

/**
 * Builds the HikariCP connection pool and the jOOQ context from the same environment variables the Spring Boot
 * application reads, so both applications use the same database and the same pool size.
 */
@Factory
public class DatabaseFactory {
  private static String env(String name, String defaultValue) {
    String value = System.getenv(name);
    return value != null ? value : defaultValue;
  }

  @Bean
  public HikariDataSource dataSource() {
    HikariConfig config = new HikariConfig();
    config.setJdbcUrl(env("DB_URL", "jdbc:postgresql://localhost:5442/benchmark"));
    config.setUsername(env("DB_USERNAME", "benchmark"));
    config.setPassword(env("DB_PASSWORD", "benchmark"));
    config.setMaximumPoolSize(Integer.parseInt(env("DB_POOL_SIZE", "10")));
    config.setPoolName("latte-web-benchmark");
    return new HikariDataSource(config);
  }

  @Bean
  public DSLContext dsl(HikariDataSource dataSource) {
    return DSL.using(dataSource, SQLDialect.POSTGRES);
  }
}
