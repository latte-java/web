/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.benchmark.springboot;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {
  private boolean active;

  private String email;

  @Column(name = "first_name")
  private String firstName;

  @Id
  private long id;

  @Column(name = "insert_instant")
  private long insertInstant;

  @Column(name = "last_name")
  private String lastName;

  public String getEmail() {
    return email;
  }

  public String getFirstName() {
    return firstName;
  }

  public long getId() {
    return id;
  }

  public long getInsertInstant() {
    return insertInstant;
  }

  public String getLastName() {
    return lastName;
  }

  public boolean isActive() {
    return active;
  }
}
