#!/bin/sh
# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

# Runs the Rhino vs GraalJS benchmark: every variant and section in its own JVM, one JVM at a time, each holding the
# shared Gradle lock (/tmp/cc-rhino-gradle.lock). Results: build/results/results.tsv, then build/results/REPORT-data.md.
#
# bench.sh does the preparation and then runs this script. Prerequisites (from the repository root):
#   npm ci
#   ./gradlew :core:transpileTypeScript                 # the Rhino-lowered ROM (projects/core/build/generated/js)
#   node benchmarks/graaljs/prepare-js.mjs              # babel-helpers, lowered workloads, the native ROM
#   ./gradlew -p benchmarks/graaljs syncLibs            # GraalJS + Rhino jars, harness classes
#
# Usage: benchmarks/graaljs/run-bench.sh [variants...]   (default: rhino rhino-shared rhino-compiled rhino-aot
#        rhino-opt9 graal graal-native)
# Extra variants: graal-native-limit, graal-native-listener (cost of a statement limit / an execution listener);
# rhino-shared (interpreter, every script compiled once per JVM and shared by all contexts), rhino-compiled (compiled
# mode, shared), rhino-aot (compiled mode, classes generated ahead of time by ClassCompiler into build/rhino-aot; its
# runs start with a `precompile` JVM). Extra sections: tickblock (design (b): one virtual thread per computer), warmup
# (the warm-up curve per workload, for the JIT comparison).
# Environment: COLD_RUNS (default 7), SECTIONS (default: workloads warmup context suspend tick tickblock heap), JVM_OPTS
# (default -Xmx4G), BENCH_OPTS (extra -Dbench.* properties), JAVA_HOME (e.g. an Oracle GraalVM, for the JIT column),
# GRAAL_LIBS (the GraalJS jars, default build/libs-graal; must match a GraalVM's compiler version), RESULTS_TSV (default
# build/results/results.tsv), BENCH_LOCK (see below). Every run also logs the load average to build/results/load.log.
set -e
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
java=${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk-amd64}/bin/java
jvm_opts=${JVM_OPTS:--Xmx4G}
cold_runs=${COLD_RUNS:-7}
results="$here/build/results"
mkdir -p "$results"
tsv=${RESULTS_TSV:-$results/results.tsv}
graal_libs=${GRAAL_LIBS:-$here/build/libs-graal}
# Every JVM takes the shared lock; BENCH_LOCK= (empty) when the caller already holds it for the whole run
# (flock /tmp/cc-rhino-gradle.lock env BENCH_LOCK= run-bench.sh …), so no build runs between the JVMs.
lock=${BENCH_LOCK-flock /tmp/cc-rhino-gradle.lock}
variants=${*:-rhino rhino-shared rhino-compiled rhino-aot rhino-opt9 graal graal-native}

# Machine load during the run (other builds, e.g. Gradle, would show up here).
(while true; do
    echo "$(date +%T) load $(cut -d' ' -f1-3 /proc/loadavg) gradle-jvms $(ps -eo args | grep -cE '[G]radleDaemon|[G]radleWrapperMain')"
    sleep 10
done) >> "$results/load.log" &
logger=$!
trap 'kill $logger 2>/dev/null' EXIT

run() { # variant section
    variant=$1
    section=$2
    case $variant in
        graal-native*)
            rom="$here/build/js/rom-native"; workloads="$here/workloads" ;;
        *)
            rom="$root/projects/core/build/generated/js"; workloads="$here/build/js/workloads-rhino" ;;
    esac
    case $variant in
        graal*)
            engine_path="--enable-native-access=org.graalvm.truffle --module-path $graal_libs --add-modules org.graalvm.polyglot" ;;
        *)
            engine_path="" ;;
    esac
    cp="$here/build/classes/java/main"
    case $variant in rhino*) cp="$cp:$(ls "$here"/build/libs-rhino/*.jar | tr '\n' ':')" ;; esac
    start=$(date +%s%N)
    # shellcheck disable=SC2086
    $lock "$java" $jvm_opts $engine_path $BENCH_OPTS -cp "$cp" \
        -Dbench.rom="$rom" -Dbench.workloads="$workloads" -Dbench.helpers="$here/build/js/babel-helpers.js" \
        -Dbench.aot="$here/build/rhino-aot" \
        bench.Bench "$variant" "$section" "$tsv"
    end=$(date +%s%N)
    printf '%s\trun\t%s\twall_ms\t%s\n' "$variant" "$section" "$(( (end - start) / 1000000 ))" >> "$tsv"
}

for variant in $variants; do
    if [ "$variant" = rhino-aot ]; then
        # Class names are deterministic and index.tsv is rewritten, so an old directory is simply overwritten.
        mkdir -p "$here/build/rhino-aot"
        run rhino-aot precompile
    fi
    i=0
    while [ $i -lt "$cold_runs" ]; do
        run "$variant" cold
        i=$((i + 1))
    done
    for section in ${SECTIONS:-workloads warmup context suspend tick tickblock heap}; do
        run "$variant" "$section"
    done
done
report="$results/REPORT-data.md"
[ -z "$RESULTS_TSV" ] || report="${tsv%.tsv}-REPORT-data.md"
python3 -I "$here/report.py" "$tsv" > "$report"
echo "Wrote $report"
