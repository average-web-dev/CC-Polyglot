// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Compile a TypeScript project for Rhino: type-check it with tsc, emit it with Babel.
//
// - tsc type-checks the project (its tsconfig's compiler options, without emitting anything: the ROM's tsconfig sets
//   `noEmit`, so that a plain `tsc -p` or an editor only checks).
// - Babel compiles every source file of the project on its own: @babel/preset-typescript strips the types, then
//   babel-preset-rhino (./babel-preset-rhino) lowers what Rhino lacks or gets wrong (async functions, classes, block
//   scoping in loops, spread in calls, …) and turns ES modules into CommonJS. Its runtime helpers come from the
//   engine's native `babel-helpers` module.
//
// The two run in parallel: Babel in a worker thread, which starts loading Babel right away and compiles the files as
// soon as tsc has parsed the project, while tsc checks it.
//
// Output files go where tsc would put them (`outDir` / `rootDir`), with source maps if the tsconfig asks for them
// (`sourceMap` or `inlineSourceMap`, mapping straight to the .ts sources). As with tsc, `noEmitOnError` writes nothing
// when there are errors.
//
// Projects write ES module syntax (`import fs from "fs"`, `export function main…`). TypeScript's CommonJS forms
// (`import x = require("x")`, `export =`) still compile, unless the tsconfig opts out of them with a top-level
// `"ccRhino": { "esModuleSyntaxOnly": true }` (the ROM and the tests do; the option is not inherited through
// `extends`). `"ccRhino": { "copyJson": true }` also copies the project's `.json` files (the ROM's service units).
//
// Two more `ccRhino` options for the ROM: `commandManifest` (a path below `outDir`) writes the command metadata of
// every program that exports `const command = defineCommand({…})` as JSON (see `commandManifest` below), and `assets`
// (paths below `rootDir`) copies those files or directories unchanged to `outDir`.
//
// Usage: npx tsx src/build/compile-ts.mjs --project <tsconfig.json>

import fs from "node:fs";
import path from "node:path";
import process from "node:process";
import { Worker, isMainThread, parentPort } from "node:worker_threads";

if (isMainThread) {
    await main();
} else {
    await babelWorker();
}

/**
 * @typedef {{ fileName: string, text: string, outFile: string, module: boolean }} Source A file to compile.
 * @typedef {{ sources: Source[], sourceMaps: boolean | "inline", inlineSources: boolean }} Job
 * @typedef {{ outputs: [string, string][], errors: string[] }} Result Output files with their contents.
 */

/** The worker: compile the files it is sent with Babel. */
async function babelWorker() {
    const { transformSync } = await import("@babel/core");
    const { default: presetTypescript } = await import("@babel/preset-typescript");
    const { default: babelPresetRhino } = await import("./babel-preset-rhino/index.mjs");

    parentPort.once("message", (/** @type {Job} */ { sources, sourceMaps, inlineSources }) => {
        /** @type {Result} */
        const result = { outputs: [], errors: [] };
        for (const { fileName, text, outFile, module } of sources) {
            let transformed;
            try {
                transformed = transformSync(text, {
                    filename: fileName,
                    sourceFileName: path.relative(path.dirname(outFile), fileName).split(path.sep).join("/"),
                    babelrc: false,
                    configFile: false,
                    // A file that is not a module (e.g. the bios) runs in the global scope: Babel must not add
                    // top-level declarations to it.
                    sourceType: module ? "module" : "script",
                    // Presets run last to first: types are stripped before the Rhino transforms.
                    presets: [babelPresetRhino, presetTypescript],
                    comments: true,
                    compact: false,
                    sourceMaps,
                });
            } catch (e) {
                result.errors.push(`Babel failed on ${fileName}: ${e.message}`);
                continue;
            }

            let code = transformed.code + "\n";
            if (sourceMaps === true) {
                const mapFile = outFile + ".map";
                const map = { ...transformed.map, file: path.basename(outFile) };
                if (!inlineSources) delete map.sourcesContent;
                result.outputs.push([mapFile, JSON.stringify(map)]);
                code += `//# sourceMappingURL=${path.basename(mapFile)}\n`;
            }
            result.outputs.push([outFile, code]);
        }
        parentPort.postMessage(result);
    });
}

async function main() {
    const projectIndex = process.argv.indexOf("--project");
    if (projectIndex < 0 || projectIndex + 1 >= process.argv.length) {
        process.stderr.write("Usage: compile-ts.mjs --project <tsconfig.json>\n");
        process.exit(2);
    }

    // Start the worker first: it loads Babel while we load tsc.
    const worker = new Worker(new URL(import.meta.url));
    /** @type {Promise<Result>} */
    const babelResult = new Promise((resolve, reject) => {
        worker.once("message", resolve);
        worker.once("error", reject);
        worker.once("exit", (code) => reject(new Error(`The Babel worker exited with code ${code}`)));
    });
    // Unexpected failures surface when awaited, not as an unhandled rejection before that.
    babelResult.catch(() => {});

    const { default: ts } = await import("typescript");

    const formatHost = {
        getCanonicalFileName: (fileName) => fileName,
        getCurrentDirectory: ts.sys.getCurrentDirectory,
        getNewLine: () => ts.sys.newLine,
    };
    const report = (diagnostics) => {
        if (diagnostics.length === 0) return;
        process.stderr.write(ts.formatDiagnosticsWithColorAndContext(diagnostics, formatHost));
    };
    const error = (file, node, messageText) => ({
        category: ts.DiagnosticCategory.Error,
        code: 0,
        file,
        start: node?.getStart(file),
        length: node ? node.getEnd() - node.getStart(file) : undefined,
        messageText,
    });

    const config = ts.getParsedCommandLineOfConfigFile(process.argv[projectIndex + 1], {}, {
        ...ts.sys,
        onUnRecoverableConfigFileDiagnostic: (diagnostic) => {
            report([diagnostic]);
            process.exit(1);
        },
    });
    if (config.errors.length > 0) {
        report(config.errors);
        process.exit(1);
    }
    const options = config.options;

    // Parse the project (resolving its imports), without emitting anything.
    const program = ts.createProgram({
        rootNames: config.fileNames,
        options: { ...options, noEmit: true },
        projectReferences: config.projectReferences,
    });

    // The source files Babel compiles (what tsc would emit): no declaration files, nothing from node_modules. Files
    // outside the tsconfig's "include" that are imported anyway are emitted too, as tsc does.
    const ignoreCase = !ts.sys.useCaseSensitiveFileNames;
    const sources = program.getSourceFiles().filter((file) => !file.isDeclarationFile
        && !program.isSourceFileFromExternalLibrary(file) && !program.isSourceFileDefaultLibrary(file));
    /** @type {Source[]} */
    const jobs = [];
    const sourceFiles = new Map();
    for (const file of sources) {
        const commandLine = config.fileNames.includes(file.fileName) ? config
            : { ...config, fileNames: [...config.fileNames, file.fileName] };
        const outFile = ts.getOutputFileNames(commandLine, file.fileName, ignoreCase)
            .find((name) => /\.[cm]?js$/.test(name));
        if (outFile !== undefined) {
            jobs.push({ fileName: file.fileName, text: file.text, outFile, module: ts.isExternalModule(file) });
            sourceFiles.set(jobs[jobs.length - 1], file);
        }
    }
    worker.postMessage(/** @type {Job} */ ({
        sources: jobs,
        sourceMaps: options.inlineSourceMap ? "inline" : options.sourceMap ? true : false,
        inlineSources: options.inlineSources === true,
    }));

    // Type-check meanwhile.
    const diagnostics = [...ts.getPreEmitDiagnostics(program)];

    // TypeScript's CommonJS module forms: rejected where the project asks for ES module syntax only.
    if (config.raw?.ccRhino?.esModuleSyntaxOnly === true) {
        for (const file of sources) {
            for (const statement of file.statements) {
                if (ts.isImportEqualsDeclaration(statement)
                    && ts.isExternalModuleReference(statement.moduleReference)) {
                    diagnostics.push(error(file, statement,
                        "Use ES module syntax: `import x from \"m\"` (or `import * as x`, `import { a } from \"m\"`) " +
                        "instead of `import x = require(\"m\")`."));
                } else if (ts.isExportAssignment(statement) && statement.isExportEquals) {
                    diagnostics.push(error(file, statement,
                        "Use ES module syntax: named exports (`export function f…`, `export { a, b }`) instead of " +
                        "`export = …`. (A module whose value must be `module.exports` itself assigns " +
                        "`module.exports`.)"));
                }
            }
        }
    }

    const ccRhino = config.raw?.ccRhino ?? {};
    /** @type {[string, string | Buffer][]} */
    const extraOutputs = [];
    if (typeof ccRhino.commandManifest === "string") {
        const outDir = options.outDir ?? path.dirname(process.argv[projectIndex + 1]);
        const manifest = commandManifest(ts, program.getTypeChecker(),
            jobs.map((job) => ({ ...job, sourceFile: sourceFiles.get(job) })), outDir, diagnostics, error);
        extraOutputs.push([path.join(outDir, ccRhino.commandManifest), JSON.stringify(manifest, null, 1) + "\n"]);
    }
    if (Array.isArray(ccRhino.assets)) {
        const rootDir = options.rootDir ?? path.dirname(process.argv[projectIndex + 1]);
        const outDir = options.outDir ?? rootDir;
        const copy = (from) => {
            const stat = fs.statSync(from);
            if (stat.isDirectory()) {
                for (const name of fs.readdirSync(from)) copy(path.join(from, name));
            } else {
                extraOutputs.push([path.join(outDir, path.relative(rootDir, from)), fs.readFileSync(from)]);
            }
        };
        for (const asset of ccRhino.assets) copy(path.join(rootDir, asset));
    }

    const { outputs, errors } = await babelResult;
    outputs.push(...extraOutputs);
    diagnostics.push(...errors.map((message) => error(undefined, undefined, message)));

    const failed = diagnostics.some((d) => d.category === ts.DiagnosticCategory.Error);
    report(ts.sortAndDeduplicateDiagnostics(diagnostics));
    if (!failed || !options.noEmitOnError) {
        for (const [fileName, text] of outputs) {
            fs.mkdirSync(path.dirname(fileName), { recursive: true });
            fs.writeFileSync(fileName, text);
        }
        // Data files that belong to the program (the ROM's service units) are copied as they are.
        if (config.raw?.ccRhino?.copyJson === true && options.outDir && options.rootDir) {
            copyJson(options.rootDir, options.outDir);
        }
    }
    process.exit(failed ? 1 : 0);
}

/** Copy the `.json` files under `from` (not tsconfigs) to the same relative paths under `to`. */
function copyJson(from, to) {
    for (const entry of fs.readdirSync(from, { withFileTypes: true })) {
        const source = path.join(from, entry.name);
        if (entry.isDirectory()) {
            if (entry.name !== "node_modules") copyJson(source, path.join(to, entry.name));
        } else if (entry.name.endsWith(".json") && !entry.name.startsWith("tsconfig")) {
            fs.mkdirSync(to, { recursive: true });
            fs.copyFileSync(source, path.join(to, entry.name));
        }
    }
}

/**
 * The command metadata of the project's programs (#79), for the shell's Tab completion, `help` and `man` without
 * loading every program: `{ "/rom/bin/ls": { definition: {…} }, … }`, keyed by the program's path below `outDir`
 * without `.js`. A program is a module with `export const command = defineCommand({…})`; the definition is evaluated
 * statically (literals, arrays, objects, string concatenation, `as const`, and identifiers of constants initialised
 * that way). What cannot be evaluated (functions: custom completion or validation) is left out and the entry marked
 * `"dynamic": true`, so the shell loads such a program's `command` itself.
 */
function commandManifest(ts, checker, jobs, outDir, diagnostics, error) {
    const calleeName = (call) => ts.isPropertyAccessExpression(call.expression) ? call.expression.name.text
        : ts.isIdentifier(call.expression) ? call.expression.text : undefined;
    const NOT_STATIC = Symbol("not static");
    const INCOMPLETE = Symbol("incomplete");
    const evaluate = (node, depth = 0) => {
        if (depth > 20) return NOT_STATIC;
        while (ts.isParenthesizedExpression(node) || ts.isAsExpression(node) || ts.isSatisfiesExpression(node)
            || ts.isTypeAssertionExpression(node)) node = node.expression;
        if (ts.isStringLiteral(node) || ts.isNoSubstitutionTemplateLiteral(node)) return node.text;
        if (ts.isNumericLiteral(node)) return Number(node.text);
        if (node.kind === ts.SyntaxKind.TrueKeyword) return true;
        if (node.kind === ts.SyntaxKind.FalseKeyword) return false;
        if (node.kind === ts.SyntaxKind.NullKeyword) return null;
        if (ts.isPrefixUnaryExpression(node) && node.operator === ts.SyntaxKind.MinusToken) {
            const value = evaluate(node.operand, depth + 1);
            return typeof value === "number" ? -value : NOT_STATIC;
        }
        if (ts.isBinaryExpression(node) && node.operatorToken.kind === ts.SyntaxKind.PlusToken) {
            const left = evaluate(node.left, depth + 1), right = evaluate(node.right, depth + 1);
            return left === NOT_STATIC || right === NOT_STATIC ? NOT_STATIC : left + right;
        }
        if (ts.isTemplateExpression(node)) {
            let text = node.head.text;
            for (const span of node.templateSpans) {
                const value = evaluate(span.expression, depth + 1);
                if (value === NOT_STATIC) return NOT_STATIC;
                text += String(value) + span.literal.text;
            }
            return text;
        }
        // A subcommand: `defineCommand({…})` stands for its definition.
        if (ts.isCallExpression(node) && node.arguments.length === 1 && calleeName(node) === "defineCommand") {
            return evaluate(node.arguments[0], depth + 1);
        }
        if (ts.isArrayLiteralExpression(node)) {
            const values = node.elements.map((element) => evaluate(element, depth + 1));
            return values.includes(NOT_STATIC) ? NOT_STATIC : values;
        }
        if (ts.isObjectLiteralExpression(node)) {
            const object = {};
            let complete = true;
            for (const property of node.properties) {
                let name, value;
                if (ts.isPropertyAssignment(property)) {
                    name = ts.isComputedPropertyName(property.name) ? evaluate(property.name.expression, depth + 1)
                        : property.name.text;
                    value = evaluate(property.initializer, depth + 1);
                } else if (ts.isShorthandPropertyAssignment(property)) {
                    name = property.name.text;
                    value = evaluate(property.name, depth + 1);
                } else if (ts.isSpreadAssignment(property)) {
                    const spread = evaluate(property.expression, depth + 1);
                    if (spread === NOT_STATIC || spread === null || typeof spread !== "object") return NOT_STATIC;
                    Object.assign(object, spread);
                    if (spread[INCOMPLETE]) complete = false;
                    continue;
                } else {
                    name = NOT_STATIC;
                }
                if (name === NOT_STATIC) return NOT_STATIC;
                if (value === NOT_STATIC) complete = false;
                else object[name] = value;
            }
            if (!complete) object[INCOMPLETE] = true;
            return object;
        }
        if (ts.isIdentifier(node) || ts.isPropertyAccessExpression(node)) {
            let symbol = checker.getSymbolAtLocation(node);
            if (symbol && symbol.flags & ts.SymbolFlags.Alias) symbol = checker.getAliasedSymbol(symbol);
            const declaration = symbol?.valueDeclaration;
            if (declaration && ts.isVariableDeclaration(declaration) && declaration.initializer
                && (ts.getCombinedNodeFlags(declaration) & ts.NodeFlags.Const)) {
                return evaluate(declaration.initializer, depth + 1);
            }
            if (declaration && ts.isPropertyAssignment(declaration)) return evaluate(declaration.initializer, depth + 1);
            return NOT_STATIC;
        }
        return NOT_STATIC;
    };
    // Strip the markers; report whether anything was left out.
    const clean = (value) => {
        if (Array.isArray(value)) return value.reduce((dynamic, item) => clean(item) || dynamic, false);
        if (value === null || typeof value !== "object") return false;
        let dynamic = value[INCOMPLETE] === true;
        delete value[INCOMPLETE];
        for (const key of Object.keys(value)) dynamic = clean(value[key]) || dynamic;
        return dynamic;
    };

    const manifest = {};
    for (const job of jobs) {
        if (!job.module) continue;
        const file = job.sourceFile;
        for (const statement of file.statements) {
            if (!ts.isVariableStatement(statement)
                || !statement.modifiers?.some((m) => m.kind === ts.SyntaxKind.ExportKeyword)) continue;
            for (const declaration of statement.declarationList.declarations) {
                if (!ts.isIdentifier(declaration.name) || declaration.name.text !== "command") continue;
                const call = declaration.initializer;
                if (!call || !ts.isCallExpression(call) || call.arguments.length !== 1) continue;
                if (calleeName(call) !== "defineCommand") continue;
                const definition = evaluate(call.arguments[0]);
                if (definition === NOT_STATIC || typeof definition !== "object" || Array.isArray(definition)) {
                    diagnostics.push(error(file, call.arguments[0],
                        "The command definition must be an object literal (for the command manifest)."));
                    continue;
                }
                const dynamic = clean(definition);
                const key = "/" + path.relative(outDir, job.outFile).split(path.sep).join("/").replace(/\.js$/, "");
                manifest[key] = dynamic ? { definition, dynamic } : { definition };
            }
        }
    }
    return Object.fromEntries(Object.keys(manifest).sort().map((key) => [key, manifest[key]]));
}
