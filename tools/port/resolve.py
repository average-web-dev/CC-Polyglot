# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

"""resolve.py <file> <resolutions.json>: replaces the conflict blocks of <file>, in order, by the given texts.

A resolution is a string, or "ours" / "theirs" to keep one side.
"""
import json
import re
import sys

path, res_path = sys.argv[1], sys.argv[2]
with open(path) as f:
    text = f.read()
with open(res_path) as f:
    resolutions = json.load(f)

pattern = re.compile(r"<<<<<<< [^\n]*\n(.*?)(?:\|\|\|\|\|\|\| [^\n]*\n.*?)?=======\n(.*?)>>>>>>> [^\n]*\n", re.S)
blocks = list(pattern.finditer(text))
if len(blocks) != len(resolutions):
    sys.exit(f"{path}: {len(blocks)} conflict blocks, {len(resolutions)} resolutions")

out, last = [], 0
for m, r in zip(blocks, resolutions):
    out.append(text[last:m.start()])
    out.append(m.group(1) if r == "ours" else m.group(2) if r == "theirs" else r)
    last = m.end()
out.append(text[last:])
result = "".join(out)
with open(path, "w") as f:
    f.write(result)
