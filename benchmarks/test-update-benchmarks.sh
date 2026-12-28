#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#

# Use case: Publishing a run ranks each scenario, publishes the median trial and needs a results file.
set -euo pipefail
cd "$(dirname "$0")"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir "$work/benchmarks"
cp update-benchmarks.sh run-conditions.jq BENCHMARKS.md "$work/benchmarks/"
cp ../README.md "$work/"
cd "$work/benchmarks"
cat > run.json <<'JSON'
{
  "timestamp":"2026-12-23T00:00:00Z",
  "system":{"os":"Linux","arch":"aarch64","osVersion":"Ubuntu","machineModel":"c6g.metal","cpuModel":"Neoverse-N1","cpuCores":64,"ramGB":125,"javaVersion":"openjdk 25"},
  "tools":{"libraryVersions":{"Latte Web":"1.2.3"},"wrkVersion":"wrk 4.2.0 [epoll]"},
  "results":[
    {"scenario":"user-by-id","server":"self","config":{"threads":12,"connections":100,"duration":"30s"},"metrics":{"rps":70,"avg_latency_us":9999,"p50_us":9999,"p99_us":9999,"duration_us":1000000,"errors_connect":0,"errors_read":0,"errors_write":0,"errors_timeout":0,"errors_status":0}},
    {"scenario":"user-by-id","server":"self","config":{"threads":12,"connections":100,"duration":"30s"},"metrics":{"rps":80,"avg_latency_us":1500,"p50_us":1004,"p99_us":3000,"duration_us":2000000,"errors_connect":0,"errors_read":3,"errors_write":0,"errors_timeout":0,"errors_status":0}},
    {"scenario":"user-by-id","server":"self","config":{"threads":12,"connections":100,"duration":"30s"},"metrics":{"rps":90,"avg_latency_us":9999,"p50_us":9999,"p99_us":9999,"duration_us":1000000,"errors_connect":0,"errors_read":0,"errors_write":0,"errors_timeout":0,"errors_status":0}},
    {"scenario":"user-by-id","server":"spring-boot","config":{"threads":12,"connections":100,"duration":"30s"},"metrics":{"rps":1000,"avg_latency_us":100,"p50_us":90,"p99_us":300,"duration_us":1000000,"errors_connect":0,"errors_read":0,"errors_write":0,"errors_timeout":0,"errors_status":0}},
    {"scenario":"user-by-id-high-concurrency","server":"spring-boot","config":{"threads":12,"connections":1000,"duration":"30s"},"metrics":{"rps":50,"avg_latency_us":100,"p50_us":90,"p99_us":300,"duration_us":1000000,"errors_connect":0,"errors_read":0,"errors_write":0,"errors_timeout":0}}
  ]
}
JSON
./update-benchmarks.sh run.json

# The median trial is published, ranked, in the report and the root README.
for report in BENCHMARKS.md ../README.md; do
  grep -Fx '| 1 | Spring Boot | 1,000 | 0 | 0.10 | 0.09 | 0.30 | 100.0 % | 1,250.0 % |' "$report"
  grep -Fx '| 2 | Latte Web | 80 | 1.5 | 1.50 | 1.00 | 3.00 | 8.0 % | 100.0 % |' "$report"
  grep -F 'c6g.metal, Neoverse-N1, 64 cores, 125 GB RAM' "$report"
  grep -F 'Latte Web 1.2.3, wrk 4.2.0' "$report"
  grep -Fx './update-benchmarks.sh results/run.json' "$report"
done
grep -Fx '## `user-by-id` (12 threads, 100 connections)' BENCHMARKS.md
grep -Fx '## `user-by-id-high-concurrency` (12 threads, 1,000 connections)' BENCHMARKS.md
grep -Fx '| 1 | Spring Boot | 50 | 0 | 0.10 | 0.09 | 0.30 | 100.0 % | — |' BENCHMARKS.md
grep -Fx '| Settings | 30s per scenario, median of 3 trials |' BENCHMARKS.md
if grep -F 'high-concurrency' ../README.md; then exit 1; fi

# A results file is required, and publishing leaves no copy of it behind.
if ./update-benchmarks.sh; then exit 1; fi
if ./update-benchmarks.sh missing.json; then exit 1; fi
if [[ -e results ]]; then exit 1; fi

# Old results must distinguish a suggested command from a recorded invocation.
grep -Fx 'The original command was not recorded. This example uses the available run settings.' BENCHMARKS.md
grep -Fx './run-benchmarks.sh --trials 3' BENCHMARKS.md

# Preserve the exact command, including a shell-escaped argument.
command='./run-benchmarks.sh --label test\ run'
jq --arg cmd "$command" '.command = $cmd' run.json > recorded.json
./update-benchmarks.sh recorded.json
grep -Fx "$command" BENCHMARKS.md
grep -Fx "$command" ../README.md
if grep -F 'original command was not recorded' BENCHMARKS.md ../README.md; then exit 1; fi

# Publishing twice leaves the same report.
cp BENCHMARKS.md once.md
./update-benchmarks.sh recorded.json
cmp once.md BENCHMARKS.md
echo "PASS"
