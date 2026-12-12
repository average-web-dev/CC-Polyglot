#!/usr/bin/env bash
# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

# build_tree.sh <repo> <ref> <outdir>: extracts the scoped upstream paths of <ref>, mapped to our names, into <outdir>
set -euo pipefail
repo=$1 ref=$2 out=$3
here=$(cd "$(dirname "$0")" && pwd)
rm -rf "$out"; mkdir -p "$out"
scope=(projects/common projects/common-api projects/forge projects/forge-api projects/fabric projects/fabric-api buildSrc gradle gradle.properties settings.gradle.kts build.gradle.kts)
git -C "$repo" archive "$ref" -- "${scope[@]}" | tar -x -C "$out"
python3 -I "$here/maptree.py" "$out"
