#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

# Pulls an upstream CC: Tweaked version branch into a port branch (used for mc/26.1.2, pilot A1 of #117):
#   1. extracts upstream's fork point and the target branch, rewritten to our names (mapname.py), into <work>/base and
#      <work>/theirs,
#   2. stores them as two commits, refs/port/base-mapped and refs/port/<branch>-mapped (the second a child of the first),
#   3. cherry-picks the second onto the current branch, so Git's 3-way merge (with rename detection) applies upstream's
#      port to our code. Conflicts are left for the caller; resolve.py helps with them.
#
# Usage, from the port worktree: tools/port/rebuild.sh <upstream ref> <work dir>
#   e.g. tools/port/rebuild.sh refs/upstream/mc-26.1 /tmp/port
# The upstream refs come from UPSTREAM_SYNC.md's fetch command. DISCARDS uncommitted changes of the worktree.
set -euo pipefail
ref=$1 work=$2
here=$(cd "$(dirname "$0")" && pwd)
fork=95d4b99b1 # our fork point on upstream mc-1.21.x (UPSTREAM_SYNC.md)
name=${ref##*/}
mkdir -p "$work"
"$here/build_tree.sh" . "$fork" "$work/base"
"$here/build_tree.sh" . "$ref" "$work/theirs"
rm -f "$work/idx.base" "$work/idx.theirs"
TB=$(GIT_INDEX_FILE=$work/idx.base git --work-tree="$work/base" add -A -f . >/dev/null && GIT_INDEX_FILE=$work/idx.base git --work-tree="$work/base" write-tree)
TT=$(GIT_INDEX_FILE=$work/idx.theirs git --work-tree="$work/theirs" add -A -f . >/dev/null && GIT_INDEX_FILE=$work/idx.theirs git --work-tree="$work/theirs" write-tree)
B=$(git commit-tree "$TB" -m "upstream mc-1.21.x $fork, mapped to CC: Polyglot names (port base)")
T=$(git commit-tree "$TT" -p "$B" -m "upstream $name, mapped to CC: Polyglot names")
git update-ref refs/port/base-mapped "$B"
git update-ref "refs/port/$name-mapped" "$T"
git reset -q --hard HEAD
git clean -fdq
git -c merge.renameLimit=20000 cherry-pick --no-commit "refs/port/$name-mapped" > "$work/cherry-pick.log" 2>&1 || true
git status --short | awk '{print $1}' | sort | uniq -c
