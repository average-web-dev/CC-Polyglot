#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

# Prints the Gradle test tasks a change needs, from the files it touches. Usage, from the project directory:
#
#   tools/affected-tests.sh [<base>]        # files changed since <base> (default: origin/master), committed or not
#   tools/affected-tests.sh --run [<base>]  # and run them through tools/gradle-agent.sh (--exclusive with gametests)
#   tools/affected-tests.sh --run --rerun [<base>]  # the same, but run every test task again even if up to date
#
# The mapping is coarse on purpose: a path it does not know runs everything, and anything that can change what a
# computer or turtle does in the game (Java of core, core-api, common, the loaders, the ROM's device programs, the
# gametest mod) runs the gametests. The full run before a release stays the GitHub CI (workflow_dispatch or a v* tag).

set -euo pipefail

run=0
rerun=0
while [[ ${1:-} == --* ]]; do
    case $1 in
        --run) run=1 ;;
        --rerun) rerun=1 ;;
        *) echo "Unknown option $1" >&2; exit 2 ;;
    esac
    shift
done
base=${1:-origin/master}

mapfile -t files < <({
    git diff --name-only "$(git merge-base "$base" HEAD)" HEAD
    git diff --name-only HEAD
    git ls-files --others --exclude-standard
} | sort -u)

declare -A tasks=()
all=0
gametest=0
add() { for task in "$@"; do tasks[$task]=1; done; }

for file in "${files[@]}"; do
    case $file in
        # Not part of the build.
        *.md) [[ $file == projects/docs/* || $file == projects/core/src/ts/rom/man/* ]] || continue ;;&
        night-*/* | benchmarks/* | MANUAL_TESTS.md | .github/* | tools/* | REUSE.toml | LICENSES/*) ;;

        # The documentation site: its pages, scripts and checks.
        projects/docs/*) add :docs:test ;;

        # Types: the doclet and the checked-in copies.
        projects/tsdoclet/*) add :tsdoclet:test :common:test :docs:test :types-package:test ;;
        projects/common/src/test/types/*) add :common:test :docs:test :types-package:test ;;
        projects/types-package/*) add :types-package:test ;;

        # The ROM: device programs also run in the gametests.
        projects/core/src/ts/rom/bin/turtle/* | projects/core/src/ts/rom/bin/command/* \
            | projects/core/src/ts/rom/bin/equip.ts | projects/core/src/ts/rom/bin/unequip.ts \
            | projects/core/src/ts/rom/lib/turtle*.ts | projects/core/src/ts/rom/lib/internal/turtle_*.ts \
            | projects/core/src/ts/rom/lib/internal/equip.ts | projects/core/src/ts/rom/lib/internal/stripmine/*)
            add :core:test :docs:test :types-package:test; gametest=1 ;;
        projects/core/src/ts/types/*) add :core:test :docs:test :types-package:test ;;
        projects/core/src/ts/* | projects/core/src/lua/* | projects/core/src/build/* | projects/core/src/test/*)
            add :core:test :docs:test ;;

        # Java: the engine, the APIs and everything in the game.
        projects/core/src/main/* | projects/core-api/*)
            add :core:test :common:test :docs:test :tsdoclet:test :types-package:test; gametest=1 ;;
        projects/common/* | projects/common-api/* | projects/forge/* | projects/fabric/* | projects/forge-api/* \
            | projects/fabric-api/*)
            add :common:test :docs:test; gametest=1 ;;

        # Anything else (build logic, Gradle files, unknown paths): everything.
        *) all=1 ;;
    esac
done

if ((all)); then
    tasks=()
    add :core:test :common:test :docs:test :tsdoclet:test :types-package:test
    gametest=1
fi
((gametest)) && add runGametest

if ((${#tasks[@]} == 0)); then
    echo "No tests needed for these changes." >&2
    exit 0
fi

mapfile -t list < <(printf '%s\n' "${!tasks[@]}" | sort)
if ((!run)); then
    echo "${list[*]}"
    exit 0
fi

# Gradle's --rerun is an option of the task named before it, so the aggregate runGametest becomes the loaders' tasks.
args=()
for task in "${list[@]}"; do
    if ((rerun)); then
        if [[ $task == runGametest ]]; then
            args+=(:fabric:runGametest --rerun :forge:runGametest --rerun)
        else
            args+=("$task" --rerun)
        fi
    else
        args+=("$task")
    fi
done

exclusive=()
((gametest)) && exclusive=(--exclusive)
exec "$(dirname "$0")/gradle-agent.sh" "${exclusive[@]}" "${args[@]}" --continue
