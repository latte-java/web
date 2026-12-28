# Latte Web — Benchmarks

Generated benchmark results. To regenerate, run `./run-benchmarks.sh --update` in `benchmarks/`, or
`./update-benchmarks.sh <results-file>` to publish an earlier run. The servers, scenarios and database are described
in [`README.md`](README.md).

## How to read these tables

- **Requests/sec** is the throughput. Higher is better. Rows are ranked by it, best first, and **#** is the rank.
- **Errors/sec** counts connect, read, write and timeout errors and non-2xx/3xx responses.
- **vs leader** is each server's requests/sec as a percentage of the fastest server in that scenario.
- **vs Latte Web** is each server's requests/sec as a percentage of Latte Web's in that scenario.

<!-- BENCHMARKS:START -->

## `user-by-id` (12 threads, 100 connections)

| # | Server | Requests/sec | Errors/sec | Avg latency (ms) | P50 latency (ms) | P99 latency (ms) | vs leader | vs Latte Web |
|--:|:-------|--:|--:|--:|--:|--:|--:|--:|
| 1 | Latte Web | 36,905 | 0 | 2.84 | 2.52 | 10.92 | 100.0 % | 100.0 % |
| 2 | Spring Boot | 17,413 | 0 | 7.08 | 4.95 | 50.68 | 47.2 % | 47.2 % |

## `user-by-id-high-concurrency` (12 threads, 1,000 connections)

| # | Server | Requests/sec | Errors/sec | Avg latency (ms) | P50 latency (ms) | P99 latency (ms) | vs leader | vs Latte Web |
|--:|:-------|--:|--:|--:|--:|--:|--:|--:|
| 1 | Latte Web | 36,130 | 0 | 29.90 | 27.26 | 107.83 | 100.0 % | 100.0 % |
| 2 | Spring Boot | 18,868 | 0 | 52.73 | 52.09 | 86.35 | 52.2 % | 52.2 % |

## Run conditions

| Setting | Value |
|:--|:--|
| Date | 2026-12-27T22:47:21Z |
| Machine | MacBook Air, Apple M4, 10 cores, 32 GB RAM |
| OS | macOS 27.0.1 (arm64) |
| Java | openjdk version "25.0.5.1" 2026-11-17 LTS |
| Versions | wrk 4.2.0 |
| Settings | 30s per scenario, database pool of 10 connections per server |
| Commit | 009c94e |

### Benchmark command

The original command was not recorded. This example uses the available run settings.

```bash
cd benchmarks
./run-benchmarks.sh
./update-benchmarks.sh results/2026-12-27T22-47-21Z.json
```

<!-- BENCHMARKS:END -->
