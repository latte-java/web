#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#

if [[ ! -d lib ]]; then
  echo "Unable to locate library files needed to run the benchmark. [lib]. Ensure you run this from build/dist."
  exit 1
fi

MODULE_PATH=""
for f in lib/*.jar; do
  MODULE_PATH="${MODULE_PATH:+${MODULE_PATH}:}${f}"
done

ulimit -S -n 32768
exec java ${JAVA_OPTS:-} --module-path "${MODULE_PATH}" --module org.lattejava.web.benchmark/org.lattejava.web.benchmark.Main
