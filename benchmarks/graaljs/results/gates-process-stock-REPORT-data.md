### Total runtime (wall time of every JVM of the run, s)

| variant | precompile | cold | workloads | context | suspend | tick | tickblock | heap | total |
|---|---|---|---|---|---|---|---|---|---|
| rhino | – | – | – | – | – | – | – | – | 0.0 |
| rhino-aot | 1.5 | – | – | – | – | – | – | – | 1.5 |
| graal-native | – | – | – | – | – | – | – | – | 0.0 |


### Workloads after warm-up: median / p95 per iteration (ms), ratio of medians vs. rhino

| workload | rhino | rhino-aot | graal-native | rhino-aot vs rhino | graal-native vs rhino |
|---|---|---|---|---|---|


### CPU per workload iteration (ms): script thread / whole process

| workload | rhino | rhino-aot | graal-native |
|---|---|---|---|


### Cold start in a fresh JVM (median of runs, ms)

| step | rhino | rhino-aot | graal-native |
|---|---|---|---|


Runs per variant: rhino 0, rhino-aot 0, graal-native 0


### Context creation, warm (median / p95, ms)

| context | rhino | rhino-aot | graal-native |
|---|---|---|---|


### Suspend / resume round trip (median / p95 of 30 batches of 2 000, µs)

| mechanism | rhino | rhino-aot | graal-native |
|---|---|---|---|


### Time per server tick: N computers handle one event each, one thread (ms)

| computers | metric | rhino | rhino-aot | graal-native |
|---|---|---|---|---|


### Ahead-of-time compilation with ClassCompiler (one-time, per build)

| case | metric | value |
|---|---|---|
| set_opt_-1 | effective_opt_level | -1.00 |
| set_opt_0 | effective_opt_level | 9.00 |
| set_opt_1 | effective_opt_level | 9.00 |
| set_opt_9 | effective_opt_level | 9.00 |
| rom_and_workloads | ms | 1,297 |
| rom_and_workloads | modules | 205.00 |
| rom_and_workloads | failed | 0.00 |
| rom_and_workloads | class_files | 3,899 |
| rom_and_workloads | class_kib | 10,434 |


### Retained heap per context after full GC (KiB)

| contexts | rhino | rhino-aot | graal-native |
|---|---|---|---|


### Per JVM: GC time (ms) / GC count / peak heap (MiB, upper bound) / process CPU (s)

| section (median over its JVMs) | rhino | rhino-aot | graal-native |
|---|---|---|---|
| precompile | – / – / – / – | 4 / 2 / 224 / 6.7 | – / – / – / – |
| cold | – / – / – / – | – / – / – / – | – / – / – / – |
| workloads | – / – / – / – | – / – / – / – | – / – / – / – |
| context | – / – / – / – | – / – / – / – | – / – / – / – |
| suspend | – / – / – / – | – / – / – / – | – / – / – / – |
| tick | – / – / – / – | – / – / – / – | – / – / – / – |
| tickblock | – / – / – / – | – / – / – / – | – / – / – / – |
| heap | – / – / – / – | – / – / – / – | – / – / – / – |

