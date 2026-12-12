# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

"""Rewrite upstream CC: Tweaked names to CC: Polyglot names (paths and file contents).

Usage: mapname.py path <path>        -> prints the mapped path
       mapname.py text < in > out    -> maps file contents
"""
import re
import sys

RULES = [
    (r"dan200/computercraft", "dev/averagewebdev/ccpolyglot"),
    (r"dan200\.computercraft", "dev.averagewebdev.ccpolyglot"),
    (r"ComputerCraft", "CCPolyglot"),
    (r"(assets|data)/computercraft/", r"\1/cc_polyglot/"),
    (r"\bcomputercraft(?=[-.][A-Za-z.-]*(mixins\.json|accesswidener|\.toml))", "cc_polyglot"),
]
TEXT_RULES = RULES + [
    (r"\bcomputercraft:", "cc_polyglot:"),
    (r'"computercraft"', '"cc_polyglot"'),
]


def apply(rules, s):
    for a, b in rules:
        s = re.sub(a, b, s)
    return s


if __name__ == "__main__":
    if sys.argv[1] == "path":
        print(apply(RULES, sys.argv[2]))
    else:
        data = sys.stdin.buffer.read()
        try:
            text = data.decode("utf-8")
        except UnicodeDecodeError:
            sys.stdout.buffer.write(data)
            sys.exit(0)
        sys.stdout.buffer.write(apply(TEXT_RULES, text).encode("utf-8"))
