#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

# Runs ./gradlew for an AI agent so that several agents (worktrees) can build at the same time without running the
# machine out of memory. Usage, from the project directory:
#
#   tools/gradle-agent.sh [--exclusive] <gradle arguments…>
#
# - Normal builds take one of $CC_POLYGLOT_GRADLE_SLOTS slots (default 2) and wait until MemAvailable is at least
#   $CC_POLYGLOT_GRADLE_MIN_FREE_MIB (default 6144) before starting.
# - --exclusive (runGametest*, runClient/runServer, check/build) waits until no other agent build runs. While it
#   waits, it leaves a marker (cc-polyglot-gradle.pending.<pid>) that keeps new normal builds out, so a steady stream of
#   overlapping normal builds cannot starve it (flock prefers no one).
# - Always --no-daemon: `./gradlew --stop` would also stop the user's own daemons (and their running client).
#
# earlyoom on the dev machine prefers killing java processes, which includes the user's client, so stay conservative.

set -euo pipefail

slots=${CC_POLYGLOT_GRADLE_SLOTS:-2}
min_free_mib=${CC_POLYGLOT_GRADLE_MIN_FREE_MIB:-6144}
lock_dir=${CC_POLYGLOT_GRADLE_LOCK_DIR:-/tmp}

exclusive=0
if [[ ${1:-} == --exclusive ]]; then
    exclusive=1
    shift
fi

# The shared/exclusive lock also keeps out builds that still use the old `flock /tmp/cc-polyglot-gradle.lock` convention.
exec 8>"$lock_dir/cc-polyglot-gradle.lock"
pending_prefix="$lock_dir/cc-polyglot-gradle.pending."
exclusive_waiting() {
    local marker pid
    for marker in "$pending_prefix"*; do
        [[ -e $marker ]] || continue
        pid=${marker#"$pending_prefix"}
        if [[ $pid =~ ^[0-9]+$ ]] && kill -0 "$pid" 2>/dev/null; then return 0; fi
        rm -f "$marker"
    done
    return 1
}

if ((exclusive)); then
    echo "gradle-agent: waiting for exclusive access" >&2
    marker="$pending_prefix$$"
    : >"$marker"
    trap 'rm -f "$marker"' EXIT
    flock 8
    rm -f "$marker"
else
    announced=0
    while exclusive_waiting; do
        if ((!announced)); then
            echo "gradle-agent: an exclusive build is waiting, waiting for it first" >&2
            announced=1
        fi
        sleep 5
    done
    flock -s 8
    announced=0
    while :; do
        for ((i = 1; i <= slots; i++)); do
            exec 9>"$lock_dir/cc-polyglot-gradle.slot$i"
            if flock -n 9; then break 2; fi
        done
        if ((!announced)); then
            echo "gradle-agent: all $slots build slots busy, waiting" >&2
            announced=1
        fi
        sleep 5
    done
fi

free_mib() { awk '/^MemAvailable:/ { print int($2 / 1024) }' /proc/meminfo; }
announced=0
while (($(free_mib) < min_free_mib)); do
    if ((!announced)); then
        echo "gradle-agent: waiting for ${min_free_mib} MiB of free memory ($(free_mib) MiB now)" >&2
        announced=1
    fi
    sleep 15
done

export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-25-openjdk-amd64}
./gradlew --no-daemon "$@"
