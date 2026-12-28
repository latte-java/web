# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#
# Renders how a benchmark run was made: the machine, the versions and the command. update-benchmarks.sh
# uses it for BENCHMARKS.md and the root README.md. It follows the copy the http, json and jwt repositories share, less
# the cooldown, which this suite does not have, and with the results file in the update command.
#
# Arguments:
#   $format     "report" for the table in BENCHMARKS.md, "readme" for the short form in README.md
#   $heading    Markdown heading prefix of the report's run conditions, for example "##"
#   $settings   The measurement settings, in Markdown
#   $fallback   The command to suggest when the run did not record its own
#   $file       The results file, as update-benchmarks.sh takes it from the benchmarks directory

def recorded: if . == null or . == "" or . == "unknown" then "not recorded" else . end;

# The version number in a tool's version line, such as "wrk 4.2.0 [kqueue] Copyright ...".
def number: capture("(?<n>[0-9]+(\\.[0-9]+)+)").n // .;

def machine: .system | "\(.machineModel | recorded), \(.cpuModel), \(.cpuCores) cores, \(.ramGB) GB RAM";
def os: .system | "\(.osVersion // .os) (\(.arch))";
def versions: (.tools // {})
  | [(.libraryVersions // {} | to_entries[] | "\(.key) \(.value)"),
     (.jmhVersion // empty | "JMH \(number)"),
     (.wrkVersion // empty | "wrk \(number)"),
     (.h2loadVersion // empty | select(. != "") | "h2load \(number)")]
  | join(", ") | recorded;
def commit: if .git then "\(.git.commit)\(if .git.dirty then " (uncommitted changes)" else "" end)" else null end | recorded;

def command:
  (if .command then empty
   else "The original command was not recorded. This example uses the available run settings.", "" end),
  "```bash",
  "cd benchmarks",
  (.command // $fallback),
  "./update-benchmarks.sh \($file)",
  "```";

if $format == "readme" then
  "_Benchmark performed \(.timestamp[0:10]) on \(machine)._",
  "_OS: \(os)._",
  "_Java: \(.system.javaVersion)._",
  "_Versions: \(versions)._",
  "",
  command
else
  "\($heading) Run conditions",
  "",
  "| Setting | Value |",
  "|:--|:--|",
  "| Date | \(.timestamp) |",
  "| Machine | \(machine) |",
  "| OS | \(os) |",
  "| Java | \(.system.javaVersion) |",
  "| Versions | \(versions) |",
  "| Settings | \($settings) |",
  "| Commit | \(commit) |",
  "",
  "\($heading)# Benchmark command",
  "",
  command
end
