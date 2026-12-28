# Benchmarks

Compares Latte Web against other web frameworks. Every application serves the same JSON API from the same database.

## Prerequisites

- Java 25
- `latte`, `wrk`, `jq` and `curl` on the PATH
- Docker, for the default database
- A local integration build of Latte Web: run `latte int` in the repository root

## Run

```bash
# All servers, all scenarios, 30s each
./run-benchmarks.sh

# Smoke run, 5s each
./run-benchmarks.sh --quick

# One server, one scenario, three trials
./run-benchmarks.sh --servers self --scenarios user-by-id --trials 3

# Compare two runs
./compare-results.sh results/<before>.json results/<after>.json
```

Results are written to `results/<timestamp>.json`. The published results are in [`BENCHMARKS.md`](BENCHMARKS.md).

## Publish

`update-benchmarks.sh` takes a results file and rewrites the report in `BENCHMARKS.md` and the performance section of
the root `README.md`.

```bash
# Publish an earlier run
./update-benchmarks.sh results/<timestamp>.json

# Run, then publish that run
./run-benchmarks.sh --update
```

## Servers

| Server        | Directory      | Stack                                                           |
|---------------|----------------|-----------------------------------------------------------------|
| `self`        | `self/`        | Latte Web, Latte JSON, jOOQ, avaje-inject, HikariCP             |
| `spring-boot` | `spring-boot/` | Spring Boot (Tomcat, Spring MVC), Spring Data JPA, Hibernate, Jackson, HikariCP |

Every server listens on port 8080 and is built with `latte clean app` into `build/dist`.

| Endpoint              | Response                                               |
|-----------------------|--------------------------------------------------------|
| `GET /api/users/{id}` | `200` with the user as JSON, or `404` when there is none |

## Scenarios

| Scenario                      | Threads | Connections | Request                               |
|-------------------------------|--------:|------------:|---------------------------------------|
| `user-by-id`                  |      12 |         100 | `GET /api/users/{id}` with a random id |
| `user-by-id-high-concurrency` |      12 |        1000 | `GET /api/users/{id}` with a random id |

## Database

`database/docker-compose.yml` runs PostgreSQL 17 on port `5442`. `database/schema.sql` creates the `users` table and
loads 1,000,000 users (ids 1 to 1,000,000) the first time the volume is created. The runner starts the container when
nothing answers on port `5442`.

```bash
# Start
docker compose -f database/docker-compose.yml up -d --wait

# Drop the data and reload it
docker compose -f database/docker-compose.yml down -v
```

Every server reads the same settings from the environment:

| Variable       | Default                                      |
|----------------|----------------------------------------------|
| `DB_URL`       | `jdbc:postgresql://localhost:5442/benchmark` |
| `DB_USERNAME`  | `benchmark`                                  |
| `DB_PASSWORD`  | `benchmark`                                  |
| `DB_POOL_SIZE` | `10`                                         |
