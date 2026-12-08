#!/bin/sh
# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

# Runs the phase 2 GraalJS probes (one JVM per probe file). Needs the jars from `../../gradlew -p benchmarks/graaljs syncLibs`.
# Holds the shared Gradle lock so measurements and memory are not disturbed by other builds.
set -e
here=$(cd "$(dirname "$0")" && pwd)
java=${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk-amd64}/bin/java
libs="$here/../build/libs-graal"
run() {
    flock /tmp/cc-rhino-gradle.lock "$java" --enable-native-access=org.graalvm.truffle \
        -Djdk.virtualThreadScheduler.parallelism=2 --module-path "$libs" --add-modules org.graalvm.polyglot "$@"
}
run "$here/Probes.java"
for probe in InterruptProbe MoreProbes AsyncContextProbe; do
    printf "\n# %s\n" "$probe"
    run "$here/$probe.java"
done
