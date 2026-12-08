# SPDX-FileCopyrightText: 2026 average-web-dev
#
# SPDX-License-Identifier: MPL-2.0

"""Turns build/results/results.tsv (written by bench.Bench and run-bench.sh) into Markdown tables."""

import statistics
import sys
from collections import defaultdict

VARIANTS = ["rhino", "rhino-shared", "rhino-compiled", "rhino-aot", "rhino-opt9", "graal", "graal-native",
            "graal-native-limit", "graal-native-listener"]


def load(path):
    rows = defaultdict(list)  # (variant, section, case, metric) -> [values]
    with open(path, encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) != 5:
                continue
            variant, section, case, metric, value = parts
            rows[(variant, section, case, metric)].append(float(value))
    return rows


def present(rows):
    return [v for v in VARIANTS if any(k[0] == v for k in rows)]


def cases(rows, section):
    seen = []
    for (_, s, c, _) in rows:
        if s == section and c not in seen:
            seen.append(c)
    return seen


def get(rows, variant, section, case, metric, agg=statistics.median):
    values = rows.get((variant, section, case, metric))
    return agg(values) if values else None


def fmt(value, digits=2):
    if value is None:
        return "–"
    if abs(value) >= 1000:
        return f"{value:,.0f}"
    return f"{value:.{digits}f}"


def ratio(value, base):
    if value is None or base in (None, 0):
        return "–"
    return f"{value / base:.2f}×"


def table(header, body):
    out = ["| " + " | ".join(header) + " |", "|" + "|".join("---" for _ in header) + "|"]
    out += ["| " + " | ".join(row) + " |" for row in body]
    return "\n".join(out) + "\n"


def main():
    rows = load(sys.argv[1])
    variants = present(rows)
    others = [v for v in variants if v != "rhino"]
    out = []

    out.append("### Total runtime (wall time of every JVM of the run, s)\n")
    sections = ["precompile", "cold", "workloads", "context", "suspend", "tick", "tickblock", "heap"]
    body = []
    for v in variants:
        per = [get(rows, v, "run", s, "wall_ms", sum) for s in sections]
        total = sum(x for x in per if x is not None)
        body.append([v] + [fmt(x / 1000 if x is not None else None, 1) for x in per] + [fmt(total / 1000, 1)])
    out.append(table(["variant"] + sections + ["total"], body))

    out.append("\n### Workloads after warm-up: median / p95 per iteration (ms), ratio of medians vs. rhino\n")
    body = []
    for c in cases(rows, "workload"):
        base = get(rows, "rhino", "workload", c, "median_ms")
        row = [c]
        for v in variants:
            med = get(rows, v, "workload", c, "median_ms")
            p95 = get(rows, v, "workload", c, "p95_ms")
            row.append(f"{fmt(med)} / {fmt(p95)}")
        row += [ratio(get(rows, v, "workload", c, "median_ms"), base) for v in others]
        body.append(row)
    out.append(table(["workload"] + variants + [f"{v} vs rhino" for v in others], body))

    out.append("\n### CPU per workload iteration (ms): script thread / whole process\n")
    body = []
    for c in cases(rows, "workload"):
        row = [c]
        for v in variants:
            t = get(rows, v, "workload", c, "thread_cpu_per_iter_ms")
            p = get(rows, v, "workload", c, "process_cpu_per_iter_ms")
            row.append(f"{fmt(t)} / {fmt(p)}")
        body.append(row)
    out.append(table(["workload"] + variants, body))

    out.append("\n### Cold start in a fresh JVM (median of runs, ms)\n")
    body = []
    for c in cases(rows, "cold"):
        body.append([c] + [fmt(get(rows, v, "cold", c, "ms"), 1) for v in variants])
    out.append(table(["step"] + variants, body))
    runs = {v: len(rows.get((v, "cold", "jvm_to_first_result", "ms"), [])) for v in variants}
    out.append("\nRuns per variant: " + ", ".join(f"{v} {n}" for v, n in runs.items()) + "\n")

    out.append("\n### Context creation, warm (median / p95, ms)\n")
    body = [[c] + [f"{fmt(get(rows, v, 'context', c, 'median_ms'), 3)} / {fmt(get(rows, v, 'context', c, 'p95_ms'), 3)}"
                   for v in variants] for c in cases(rows, "context")]
    out.append(table(["context"] + variants, body))

    out.append("\n### Suspend / resume round trip (median / p95 of 30 batches of 2 000, µs)\n")
    body = []
    for c in cases(rows, "suspend"):
        body.append([c] + [f"{fmt(get(rows, v, 'suspend', c, 'median_us'), 3)} / {fmt(get(rows, v, 'suspend', c, 'p95_us'), 3)}"
                           if get(rows, v, 'suspend', c, 'median_us') is not None else "–" for v in variants])
    out.append(table(["mechanism"] + variants, body))

    out.append("\n### Time per server tick: N computers handle one event each, one thread (ms)\n")
    body = []
    for c in cases(rows, "tick"):
        for metric, label in [("median_ms", "median"), ("p95_ms", "p95"), ("max_ms", "max"),
                              ("thread_cpu_per_tick_ms", "thread CPU"), ("share_of_50ms_budget_pct", "% of 50 ms (median)")]:
            body.append([c, label] + [fmt(get(rows, v, "tick", c, metric)) for v in variants])
    out.append(table(["computers", "metric"] + variants, body))

    if cases(rows, "tickblock"):
        out.append("\n### Design (b) tick: every computer blocks in a host call on its own virtual thread (ms)\n")
        body = []
        for c in cases(rows, "tickblock"):
            for metric, label in [("median_ms", "median"), ("p95_ms", "p95"), ("max_ms", "max"),
                                  ("process_cpu_per_tick_ms", "process CPU"),
                                  ("share_of_50ms_budget_pct", "% of 50 ms (median)")]:
                body.append([c, label] + [fmt(get(rows, v, "tickblock", c, metric)) for v in variants])
        out.append(table(["computers", "metric"] + variants, body))

    if cases(rows, "precompile"):
        out.append("\n### Ahead-of-time compilation with ClassCompiler (one-time, per build)\n")
        body = [[c, m, fmt(get(rows, "rhino-aot", "precompile", c, m))]
                for (v, s, c, m) in rows if v == "rhino-aot" and s == "precompile"]
        out.append(table(["case", "metric", "value"], body))

    out.append("\n### Retained heap per context after full GC (KiB)\n")
    body = [[c] + [fmt(get(rows, v, "heap", c, "kib_per_context"), 0) for v in variants] for c in cases(rows, "heap")]
    out.append(table(["contexts"] + variants, body))

    out.append("\n### Per JVM: GC time (ms) / GC count / peak heap (MiB, upper bound) / process CPU (s)\n")
    body = []
    for s in sections:
        row = [s]
        for v in variants:
            gc = get(rows, v, "jvm", s, "gc_time_ms")
            cnt = get(rows, v, "jvm", s, "gc_count")
            peak = get(rows, v, "jvm", s, "peak_heap_mib")
            cpu = get(rows, v, "jvm", s, "process_cpu_ms")
            row.append(f"{fmt(gc, 0)} / {fmt(cnt, 0)} / {fmt(peak, 0)} / {fmt(cpu / 1000 if cpu is not None else None, 1)}")
        body.append(row)
    out.append(table(["section (median over its JVMs)"] + variants, body))

    print("\n".join(out))


if __name__ == "__main__":
    main()
