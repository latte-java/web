#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#

# Regenerates the report in benchmarks/BENCHMARKS.md and the summary in the root README.md from the results file
# given as the first argument. Only the text between each file's markers is replaced.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
REPORT="${SCRIPT_DIR}/BENCHMARKS.md"
README="${ROOT_DIR}/README.md"

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <results-file>" >&2
  exit 1
fi

RESULT_FILE="$1"
if [[ ! -f "${RESULT_FILE}" ]]; then
  echo "ERROR: ${RESULT_FILE} not found." >&2
  exit 1
fi
echo "Using ${RESULT_FILE}"

REPORT_BODY="$(mktemp)"
README_BODY="$(mktemp)"
PUBLISHED="$(mktemp)"
trap 'rm -f "${REPORT_BODY}" "${README_BODY}" "${PUBLISHED}"' EXIT

# A run has one result per trial for each server and scenario. Publish the trial with the median requests/sec, so that
# a row's throughput, latency and errors all come from one trial. With an even number of trials that is the lower of
# the two middle ones.
TRIALS="$(jq '[.results | group_by([.server, .scenario])[] | length] | max // 1' "${RESULT_FILE}")"
jq '.results |= (group_by([.server, .scenario]) | map(sort_by(.metrics.rps) | .[((length - 1) / 2) | floor]))' \
  "${RESULT_FILE}" > "${PUBLISHED}"

if [[ "$(jq '.results | length' "${PUBLISHED}")" -eq 0 ]]; then
  echo "ERROR: ${RESULT_FILE} has no results." >&2
  exit 1
fi

# The options the results file shows were used, for runs from before the command was recorded.
FALLBACK_COMMAND="./run-benchmarks.sh"
SETTINGS="$(jq -r '.results[0].config.duration // "30s"' "${PUBLISHED}") per scenario"
if [[ "${TRIALS}" -gt 1 ]]; then
  FALLBACK_COMMAND+=" --trials ${TRIALS}"
  SETTINGS+=", median of ${TRIALS} trials"
fi
SETTINGS+="$(jq -r '.database.poolSize // empty | ", database pool of \(.) connections per server"' "${PUBLISHED}")"

# Args: $1=format (report or readme)
run_conditions() {
  jq -r --arg format "$1" --arg heading "##" --arg settings "${SETTINGS}" --arg fallback "${FALLBACK_COMMAND}" \
    --arg file "results/$(basename "${RESULT_FILE}")" -f "${SCRIPT_DIR}/run-conditions.jq" "${PUBLISHED}"
}

# Shared jq definitions. Scenarios render in a fixed order; anything else in the results file is appended in sorted
# order.
JQ_DEFS='
  def commas: (round | tostring) as $s | ($s | length) as $n
    | [range(0; $n) | $s[.:. + 1] + (if . < $n - 1 and ($n - . - 1) % 3 == 0 then "," else "" end)] | join("");
  def ordered($preferred): . as $present | ($preferred | map(select(. as $p | $present | index($p))))
    + ($present - $preferred | sort);
  def scenarios: [.results[].scenario] | unique | ordered(["user-by-id", "user-by-id-high-concurrency"]);
  def server_name: {self: "Latte Web", "spring-boot": "Spring Boot"}[.] // .;
  def row: "| " + join(" | ") + " |";
  # A number to a fixed count of decimal places.
  def fixed($places): (. * pow(10; $places) | round) as $n | pow(10; $places) as $scale
    | "\($n / $scale | floor | commas).\($n % $scale | tostring | "0" * ($places - length) + .)";
  def ms: . / 1000 | fixed(2);
  def comparison($base): if $base != null and $base > 0 then "\(. * 100 / $base | fixed(1)) %" else "—" end;
  def errors: .metrics | (.errors_connect + .errors_read + .errors_write + .errors_timeout + (.errors_status // 0)) as $e
    | if $e == 0 or (.duration_us // 0) == 0 then "0" else $e * 1000000 / .duration_us | fixed(1) end;
  # One scenario, servers ranked best first by requests/sec.
  def table($scenario): [.results[] | select(.scenario == $scenario)] | sort_by(-.metrics.rps)
    | .[0].metrics.rps as $leader
    | (map(select(.server == "self"))[0].metrics.rps) as $latte
    | "| # | Server | Requests/sec | Errors/sec | Avg latency (ms) | P50 latency (ms) | P99 latency (ms) | vs leader | vs Latte Web |",
      "|--:|:-------|--:|--:|--:|--:|--:|--:|--:|",
      (to_entries[] | .value as $v
        | [(.key + 1 | tostring), ($v.server | server_name), ($v.metrics.rps | commas), ($v | errors),
           ($v.metrics.avg_latency_us | ms), ($v.metrics.p50_us | ms), ($v.metrics.p99_us | ms),
           ($v.metrics.rps | comparison($leader)), ($v.metrics.rps | comparison($latte))]
        | row);
  def shape($scenario): first(.results[] | select(.scenario == $scenario) | .config)
    | if . == null then "" else " (\(.threads) threads, \(.connections | commas) connections)" end;
'

jq -r "${JQ_DEFS}"'
  . as $r | scenarios[] as $s
  | "## `\($s)`\($r | shape($s))", "", ($r | table($s)), ""
' "${PUBLISHED}" > "${REPORT_BODY}"
run_conditions report >> "${REPORT_BODY}"

# The README shows the first scenario of the run.
jq -r "${JQ_DEFS}"'
  . as $r | scenarios[0] as $s
  | "**Scenario: `\($s)`**\($r | shape($s))", "", ($r | table($s)), "",
    "See [benchmarks/BENCHMARKS.md](benchmarks/BENCHMARKS.md) for every scenario.", ""
' "${PUBLISHED}" > "${README_BODY}"
run_conditions readme >> "${README_BODY}"

# Replaces the lines between the start and end markers in a file, keeping the markers.
replace_between() {
  local file="$1" start="$2" end="$3" body="$4"
  if ! grep -qF "${start}" "${file}" || ! grep -qF "${end}" "${file}"; then
    echo "ERROR: ${file} has no ${start} / ${end} markers." >&2
    exit 1
  fi
  awk -v start="${start}" -v end="${end}" -v body="${body}" '
    index($0, start) { print; print ""; while ((getline line < body) > 0) print line; close(body); print ""; skip = 1; next }
    index($0, end)   { skip = 0 }
    !skip            { print }
  ' "${file}" > "${file}.tmp"
  mv "${file}.tmp" "${file}"
  echo "Updated ${file}"
}

replace_between "${REPORT}" "<!-- BENCHMARKS:START -->" "<!-- BENCHMARKS:END -->" "${REPORT_BODY}"
replace_between "${README}" "<!-- README:PERFORMANCE:START -->" "<!-- README:PERFORMANCE:END -->" "${README_BODY}"

echo "Stage both reports from the repository root"
echo "git add README.md benchmarks/BENCHMARKS.md"
