#!/bin/sh
# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

# Phase 18.0 gate probes (#83): runs one probe file (default SandboxSuite) in its own JVM, holding the shared Gradle
# lock. Needs the jars from `./gradlew -p benchmarks/graaljs syncLibs` (or syncGraal -PgraaljsVersion=<v>).
# Environment: JAVA_HOME (e.g. an Oracle GraalVM), GRAAL_LIBS (default ../build/libs-graal), JVM_OPTS (extra JVM flags),
# LOCK (default: flock on the shared lock; LOCK= when the caller holds it).
# Usage: probes/run-sandbox.sh [Probe.java] [args...]
set -e
here=$(cd "$(dirname "$0")" && pwd)
java=${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk-amd64}/bin/java
libs=${GRAAL_LIBS:-$here/../build/libs-graal}
probe=${1:-SandboxSuite.java}
[ $# -gt 0 ] && shift
lock=${LOCK-flock /tmp/cc-rhino-gradle.lock}
# shellcheck disable=SC2086
exec $lock "$java" --enable-native-access=org.graalvm.truffle ${JVM_OPTS:-} --module-path "$libs" \
    --add-modules org.graalvm.polyglot "$here/$probe" "$@"
