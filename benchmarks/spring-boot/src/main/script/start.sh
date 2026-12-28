#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#

if [[ ! -d lib ]]; then
  echo "Unable to locate library files needed to run the benchmark. [lib]. Ensure you run this from build/dist."
  exit 1
fi

CLASSPATH=""
for f in lib/*.jar; do
  CLASSPATH="${CLASSPATH:+${CLASSPATH}:}${f}"
done

ulimit -S -n 32768
exec java ${JAVA_OPTS:-} -cp "${CLASSPATH}" org.lattejava.web.benchmark.springboot.Application
