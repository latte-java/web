/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.web.benchmark.springboot;

import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Written by hand on the {@link EntityManager} because a Spring Data repository interface is always a singleton. The
 * read-only transaction is the same one Spring Data puts around {@code findById}.
 */
@Repository
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class UserRepository {
  @PersistenceContext
  private EntityManager entityManager;

  @Transactional(readOnly = true)
  public Optional<User> find(long id) {
    return Optional.ofNullable(entityManager.find(User.class, id));
  }
}
