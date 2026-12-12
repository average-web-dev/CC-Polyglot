# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import mapname
root = sys.argv[1]
moves = []
for d, dirs, files in os.walk(root):
    for f in files:
        full = os.path.join(d, f)
        rel = os.path.relpath(full, root)
        data = open(full, 'rb').read()
        try:
            text = data.decode('utf-8')
            new = mapname.apply(mapname.TEXT_RULES, text).encode('utf-8')
        except UnicodeDecodeError:
            new = data
        if new != data:
            open(full, 'wb').write(new)
        nrel = mapname.apply(mapname.RULES, rel)
        if nrel != rel:
            moves.append((rel, nrel))
for a, b in moves:
    dst = os.path.join(root, b)
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    os.replace(os.path.join(root, a), dst)
# drop empty dirs
for d, dirs, files in os.walk(root, topdown=False):
    if not os.listdir(d):
        os.rmdir(d)
