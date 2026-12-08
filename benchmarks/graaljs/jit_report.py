# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

"""The JIT comparison: Rhino and GraalJS on a stock JDK vs. on Oracle GraalVM, as Markdown tables.

Usage: python3 -I jit_report.py stock=<a.tsv>[,<b.tsv>…] graalvm=<c.tsv>[,<d.tsv>…]
Values of the same (variant, section, case, metric) from several files of one JDK are combined by their median.
"""

import statistics
import sys
from collections import defaultdict

# (column title, JDK, variant)
COLUMNS = [
    ("Rhino interpreter (stock JDK)", "stock", "rhino"),
    ("Rhino interpreter (GraalVM)", "graalvm", "rhino"),
    ("Rhino compiled, AOT (stock JDK)", "stock", "rhino-aot"),
    ("Rhino compiled, AOT (GraalVM)", "graalvm", "rhino-aot"),
    ("GraalJS interpreter-only (stock JDK)", "stock", "graal-native"),
    # With GraalJS 25.6.5.1 on GraalVM 25.0.4 the version check fails and Truffle falls back to its interpreter; the
    # JIT column needs a GraalJS release matching the GraalVM (`-PgraaljsVersion`, a third data set "graalvm-jit").
    ("GraalJS interpreter fallback (GraalVM)", "graalvm", "graal-native"),
    ("GraalJS + JIT (GraalVM)", "graalvm-jit", "graal-native"),
]


def load(spec):
    rows = defaultdict(list)
    for path in spec.split(","):
        with open(path, encoding="utf-8") as f:
            for line in f:
                parts = line.rstrip("\n").split("\t")
                if len(parts) == 5:
                    rows[tuple(parts[:4])].append(float(parts[4]))
    return rows


def get(data, jdk, variant, section, case, metric, agg=statistics.median):
    values = data.get(jdk, {}).get((variant, section, case, metric))
    return agg(values) if values else None


def fmt(value, digits=2):
    if value is None:
        return "–"
    if abs(value) >= 1000:
        return f"{value:,.0f}"
    return f"{value:.{digits}f}"


def table(header, body):
    out = ["| " + " | ".join(header) + " |", "|" + "|".join("---" for _ in header) + "|"]
    out += ["| " + " | ".join(row) + " |" for row in body]
    return "\n".join(out) + "\n"


def cases(data, section):
    seen = []
    for rows in data.values():
        for (_, s, c, _) in rows:
            if s == section and c not in seen:
                seen.append(c)
    return seen


def main():
    data = {}
    for arg in sys.argv[1:]:
        jdk, spec = arg.split("=", 1)
        data[jdk] = load(spec)
    columns = [c for c in COLUMNS if any(k[0] == c[2] for k in data.get(c[1], {}))]
    titles = [c[0] for c in columns]
    base = ("stock", "rhino")
    out = []

    def cell(jdk, variant, section, case, metric, digits=2, ratio=False):
        value = get(data, jdk, variant, section, case, metric)
        if not ratio:
            return fmt(value, digits)
        b = get(data, base[0], base[1], section, case, metric)
        r = f" ({value / b:.2f}×)" if value is not None and b else ""
        return fmt(value, digits) + r

    out.append("#### Workloads after 3 s warm-up: median per iteration (ms; ratio vs. Rhino interpreter on the stock JDK)\n")
    body = [[c] + [cell(j, v, "workload", c, "median_ms", ratio=True) for (_, j, v) in columns]
            for c in cases(data, "workload")]
    out.append(table(["workload"] + titles, body))

    out.append("\n#### Warm-up from cold: time until the rolling median stays within 10 % of the steady state (ms) / steady state (ms per iteration)\n")
    body = [[c] + [f"{cell(j, v, 'warmup', c, 'time_to_steady_ms', 0)} / {cell(j, v, 'warmup', c, 'steady_ms')}"
                   for (_, j, v) in columns] for c in cases(data, "warmup")]
    out.append(table(["workload"] + titles, body))

    out.append("\n#### Warm-up curve: median ms per iteration in each window after the workload's first run\n")
    body = []
    for c in cases(data, "warmup"):
        for w, label in [("0", "0–1 s"), ("1000", "1–2 s"), ("2000", "2–4 s"), ("4000", "4–8 s")]:
            body.append([c, label] + [cell(j, v, "warmup", c, f"median_ms_from_{w}ms") for (_, j, v) in columns])
    out.append(table(["workload", "window"] + titles, body))

    out.append("\n#### Server tick, N computers one event each, one thread (median ms; ratio vs. Rhino interpreter on the stock JDK)\n")
    body = [["tick " + c] + [cell(j, v, "tick", c, "median_ms", ratio=True) for (_, j, v) in columns]
            for c in cases(data, "tick")]
    body += [["tickblock " + c] + [cell(j, v, "tickblock", c, "median_ms", ratio=True) for (_, j, v) in columns]
             for c in cases(data, "tickblock")]
    out.append(table(["case"] + titles, body))

    out.append("\n#### Cold start in a fresh JVM (median, ms)\n")
    body = [[c] + [cell(j, v, "cold", c, "ms", 1) for (_, j, v) in columns]
            for c in ["engine_init", "first_prelude", "first_util_run", "jvm_to_first_result"]]
    out.append(table(["step"] + titles, body))

    out.append("\n#### JVM cost per section JVM (median): JIT compilation time (s, CompilationMXBean) / process CPU (s) / metaspace (MiB) / code cache (MiB)\n")
    body = []
    for s in ["cold", "workloads", "warmup", "tick", "heap"]:
        row = [s]
        for (_, j, v) in columns:
            comp = get(data, j, v, "jvm", s, "hotspot_compilation_ms")
            cpu = get(data, j, v, "jvm", s, "process_cpu_ms")
            meta = get(data, j, v, "jvm", s, "metaspace_mib")
            code = get(data, j, v, "jvm", s, "code_cache_mib")
            row.append(" / ".join([fmt(comp / 1000 if comp is not None else None, 1),
                                   fmt(cpu / 1000 if cpu is not None else None, 1), fmt(meta, 0), fmt(code, 0)]))
        body.append(row)
    out.append(table(["section"] + titles, body))

    out.append("\n#### Truffle compiler threads CPU (s) and optimizing runtime (1 = JIT active)\n")
    body = []
    for s in ["workloads", "warmup", "tick"]:
        row = [s]
        for (_, j, v) in columns:
            t = get(data, j, v, "jvm", s, "truffle_compiler_threads_cpu_ms")
            o = get(data, j, v, "jvm", s, "truffle_optimizing_runtime")
            row.append("–" if t is None else f"{fmt(t / 1000, 1)} (runtime {fmt(o, 0)})")
        body.append(row)
    out.append(table(["section"] + titles, body))

    out.append("\n#### Retained heap per context after full GC (KiB) / peak heap of the heap JVM (MiB)\n")
    body = [[c] + [cell(j, v, "heap", c, "kib_per_context", 0) for (_, j, v) in columns] for c in cases(data, "heap")]
    body.append(["peak heap (heap JVM)"] + [cell(j, v, "jvm", "heap", "peak_heap_mib", 0) for (_, j, v) in columns])
    out.append(table(["contexts"] + titles, body))

    print("\n".join(out))


if __name__ == "__main__":
    main()
