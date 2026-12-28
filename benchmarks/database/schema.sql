--
-- Copyright (c) 2026 The Latte Project
-- SPDX-License-Identifier: MIT
--

-- Runs once, when the database volume is first created. Ids are 1 to 1,000,000 with no gaps, so a load script can
-- pick any id in that range and always hit a row.
CREATE TABLE users (
  id             BIGINT       NOT NULL PRIMARY KEY,
  email          VARCHAR(255) NOT NULL UNIQUE,
  first_name     VARCHAR(255) NOT NULL,
  last_name      VARCHAR(255) NOT NULL,
  active         BOOLEAN      NOT NULL,
  insert_instant BIGINT       NOT NULL
);

INSERT INTO users (id, email, first_name, last_name, active, insert_instant)
SELECT i,
       'user' || i || '@example.com',
       'First' || i,
       'Last' || i,
       i % 10 <> 0,
       1767225600000 + i * 1000
FROM generate_series(1, 1000000) AS i;

ANALYZE users;
