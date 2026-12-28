/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.benchmark.service;

import module java.base;

import io.avaje.inject.Prototype;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.jooq.impl.SQLDataType;
import org.lattejava.web.benchmark.model.User;

@Prototype
public class UserService {
  private static final Field<Boolean> ACTIVE = DSL.field(DSL.name("active"), SQLDataType.BOOLEAN);
  private static final Field<String> EMAIL = DSL.field(DSL.name("email"), SQLDataType.VARCHAR);
  private static final Field<String> FIRST_NAME = DSL.field(DSL.name("first_name"), SQLDataType.VARCHAR);
  private static final Field<Long> ID = DSL.field(DSL.name("id"), SQLDataType.BIGINT);
  private static final Field<Long> INSERT_INSTANT = DSL.field(DSL.name("insert_instant"), SQLDataType.BIGINT);
  private static final Field<String> LAST_NAME = DSL.field(DSL.name("last_name"), SQLDataType.VARCHAR);
  private static final Table<Record> USERS = DSL.table(DSL.name("users"));
  private final DSLContext dsl;

  public UserService(DSLContext dsl) {
    this.dsl = dsl;
  }

  public Optional<User> find(long id) {
    return dsl.select(ID, EMAIL, FIRST_NAME, LAST_NAME, ACTIVE, INSERT_INSTANT)
              .from(USERS)
              .where(ID.eq(id))
              .fetchOptional(r -> new User(r.get(ID), r.get(EMAIL), r.get(FIRST_NAME), r.get(LAST_NAME), r.get(ACTIVE), r.get(INSERT_INSTANT)));
  }
}
