/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
module org.lattejava.web.benchmark {
  requires com.zaxxer.hikari;
  requires io.avaje.inject;
  requires java.sql;
  requires org.jooq;
  requires org.lattejava.http;
  requires org.lattejava.web;
  requires org.postgresql.jdbc;

  requires static org.lattejava.json;

  exports org.lattejava.web.benchmark;
  exports org.lattejava.web.benchmark.controller;
  exports org.lattejava.web.benchmark.model;
  exports org.lattejava.web.benchmark.service;

  provides io.avaje.inject.spi.InjectExtension with org.lattejava.web.benchmark.BenchmarkModule;
}
