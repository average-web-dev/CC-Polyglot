#!/bin/sh
# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

# The single command for the Rhino vs GraalJS benchmark (phase 3 of the GraalJS evaluation): prepares everything,
# then runs run-bench.sh. Gradle runs and benchmark JVMs hold /tmp/cc-rhino-gradle.lock, one at a time.
#   benchmarks/graaljs/bench.sh [variants...]
# Result: benchmarks/graaljs/build/results/REPORT-data.md (tables) and results.tsv (raw rows).
set -e
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk-amd64}
cd "$root"
[ -d node_modules ] || npm ci --no-audit --no-fund
flock /tmp/cc-rhino-gradle.lock sh -c './gradlew -q :core:transpileTypeScript; ./gradlew -q --stop'
node "$here/prepare-js.mjs"
flock /tmp/cc-rhino-gradle.lock sh -c './gradlew -q -p benchmarks/graaljs syncLibs; ./gradlew -q -p benchmarks/graaljs --stop'
exec "$here/run-bench.sh" "$@"
