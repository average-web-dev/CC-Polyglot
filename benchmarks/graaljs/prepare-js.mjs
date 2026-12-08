// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Prepares the JS the benchmark runs (into benchmarks/graaljs/build/js):
// - babel-helpers.js: the engine's babel-helpers module, generated like :core:generateBabelHelpers does;
// - workloads-rhino/: the workloads compiled with babel-preset-rhino (as the ROM is), for rhino / rhino-opt9 / graal;
// - rom-native/rom/: the ROM compiled from TypeScript *without* the Rhino lowering (types stripped, ES modules ->
//   CommonJS, helpers from babel-helpers), for the graal-native variant. The workloads run unchanged there.
// The Rhino-lowered ROM itself is the project's build output (projects/core/build/generated/js, :core:transpileTypeScript).
//
// Usage (from the repository root): node benchmarks/graaljs/prepare-js.mjs

import { execFileSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { transformSync } from "@babel/core";
import presetTypescript from "@babel/preset-typescript";

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, "../..");
const presetDir = path.join(root, "projects/core/src/build/babel-preset-rhino");
const { default: babelPresetRhino } = await import(path.join(presetDir, "index.mjs"));
const { default: modules } = await import(path.join(presetDir, "modules.mjs"));
const { default: externalHelpers } = await import(path.join(presetDir, "external-helpers.mjs"));

const out = path.join(here, "build/js");
fs.mkdirSync(out, { recursive: true });

execFileSync("npx", ["tsx", path.join(presetDir, "build-helpers.mjs"), path.join(out, "babel-helpers.js")], {
    cwd: path.join(root, "projects/core"), stdio: "inherit",
});

function write(file, code) {
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, code + "\n");
}

// Workloads: plain CommonJS with modern syntax, lowered for Rhino.
const workloadsOut = path.join(out, "workloads-rhino");
for (const name of fs.readdirSync(path.join(here, "workloads"))) {
    if (!name.endsWith(".js")) continue;
    const file = path.join(here, "workloads", name);
    const { code } = transformSync(fs.readFileSync(file, "utf8"), {
        filename: file, babelrc: false, configFile: false, sourceType: "unambiguous", presets: [babelPresetRhino],
    });
    write(path.join(workloadsOut, name), code);
}

// The ROM without the Rhino lowering.
const romSrc = path.join(root, "projects/core/src/ts/rom");
const romOut = path.join(out, "rom-native/rom");
let count = 0;
function compileDir(dir) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
        const file = path.join(dir, entry.name);
        if (entry.isDirectory()) {
            compileDir(file);
        } else if (entry.name.endsWith(".ts") && !entry.name.endsWith(".d.ts")) {
            const { code } = transformSync(fs.readFileSync(file, "utf8"), {
                filename: file, babelrc: false, configFile: false, sourceType: "module",
                presets: [presetTypescript],
                plugins: [...modules, [externalHelpers, { moduleName: "babel-helpers" }]],
            });
            write(path.join(romOut, path.relative(romSrc, file)).replace(/\.ts$/, ".js"), code);
            count++;
        }
    }
}
compileDir(romSrc);
console.log(`prepared: babel-helpers.js, ${fs.readdirSync(workloadsOut).length} workloads, ${count} native ROM files`);
