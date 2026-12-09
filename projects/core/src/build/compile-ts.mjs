// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Compile a TypeScript project for the computers' JS engines: type-check it with tsc, emit it with Babel.
//
// - tsc type-checks the project (its tsconfig's compiler options, without emitting anything: the ROM's tsconfig sets
//   `noEmit`, so that a plain `tsc -p` or an editor only checks).
// - Babel compiles every source file of the project on its own, once per engine the project is built for (Phase 18.4):
//   - Rhino: @babel/preset-typescript strips the types, then babel-preset-rhino (./babel-preset-rhino) lowers what
//     Rhino lacks or gets wrong (async functions, classes, block scoping in loops, spread in calls, …) and turns ES
//     modules into CommonJS. Its runtime helpers come from the engine's native `babel-helpers` module.
//   - GraalJS: @babel/preset-typescript strips the types and that is all: the output is native ES modules, with no
//     lowering and no helpers (./babel-preset-graaljs). A file using TypeScript's CommonJS forms (`import x =
//     require()`, `export =`) becomes CommonJS, which GraalJS loads through its CommonJS face.
//
// tsc and Babel run in parallel: Babel in a worker thread per engine, which starts loading Babel right away and
// compiles the files as soon as tsc has parsed the project, while tsc checks it.
//
// Output files go where tsc would put them (`outDir` / `rootDir`), with source maps if the tsconfig asks for them
// (`sourceMap` or `inlineSourceMap`, mapping straight to the .ts sources). As with tsc, `noEmitOnError` writes nothing
// when there are errors.
//
// The engine: `"ccRhino": { "engine": "rhino" | "graaljs" }` says what `outDir` gets; the default is GraalJS, the
// mod's only engine since Phase 18.7b. `"ccRhino": { "graaljsOutDir": "<dir>" }` builds a GraalJS output there as
// well, from the same type-check, and makes `outDir` Rhino's (the ROM and the test fixtures, which ship both until
// Rhino's build goes in 18.7d).
//
// Projects write ES module syntax (`import fs from "fs"`, `export function main…`). TypeScript's CommonJS forms
// (`import x = require("x")`, `export =`) and assignments to `module.exports` / `exports` still compile, unless the
// tsconfig opts out of them with a top-level `"ccRhino": { "esModuleSyntaxOnly": true }` (the ROM and the tests do;
// the option is not inherited through `extends`). `"ccRhino": { "copyJson": true }` also copies the project's `.json` files (the ROM's service units).
//
// Two more `ccRhino` options for the ROM: `commandManifest` (a path below `outDir`) writes the command metadata of
// every program that exports `const command = defineCommand({…})` as JSON (see `commandManifest` below), and `assets`
// (paths below `rootDir`) copies those files or directories unchanged to `outDir`. Every output directory gets them.
//
// Usage: npx tsx src/build/compile-ts.mjs --project <tsconfig.json>

import fs from "node:fs";
import path from "node:path";
import process from "node:process";
import { Worker, isMainThread, parentPort, workerData } from "node:worker_threads";

/** The engines a project can be built for. */
const ENGINES = ["rhino", "graaljs"];

/** How the ES-module-only check tells a project to export. */
const ES_EXPORTS_HINT = "Use ES module syntax: named exports (`export function f…`, `export const x`, `export { a, b }`; " +
    "a module whose value is one object: `export { x as 'module.exports' }`)";

if (isMainThread) {
    await main();
} else {
    await babelWorker();
}

/**
 * @typedef {{ fileName: string, text: string, outFile: string, module: boolean, commonJs: boolean }} Source A file
 *     to compile; `commonJs`: it uses TypeScript's CommonJS forms.
 * @typedef {{ engine: string, outDir: string | undefined }} Target An engine and where its output goes.
 * @typedef {{ sources: Source[], sourceMaps: boolean | "inline", inlineSources: boolean }} Job
 * @typedef {{ outputs: [string, string][], errors: string[] }} Result Output files with their contents.
 */

/**
 * Drops import specifiers that are only used as types (tsc's import elision). Babel 8's TypeScript preset only removes
 * those marked `type`; a type name left in an import is an unused binding of a CommonJS `require` on Rhino, but a link
 * error in a native ES module on GraalJS. The import itself stays (as `import "m"`), so the module is still loaded.
 * Runs before @babel/preset-typescript, while the type annotations are still there.
 */
function elideTypeOnlyImports() {
    // The references @babel/plugin-transform-typescript counts as types (its isInType).
    const isInType = (/** @type {import("@babel/core").NodePath} */ reference) => {
        switch (reference.parent.type) {
            case "TSTypeReference": case "TSClassImplements": case "TSInterfaceHeritage": case "TSTypeQuery":
                return true;
            case "TSQualifiedName":
                return reference.parentPath.findParent(p => p.type !== "TSQualifiedName").type !== "TSImportEqualsDeclaration";
            case "ExportSpecifier":
                return reference.parent.exportKind === "type" || reference.parentPath.parent.exportKind === "type";
            default:
                return false;
        }
    };
    return {
        name: "elide-type-only-imports",
        visitor: {
            Program(program) {
                for (const statement of program.get("body")) {
                    if (!statement.isImportDeclaration() || statement.node.importKind === "type") continue;
                    for (const specifier of statement.get("specifiers")) {
                        if (specifier.node.importKind === "type") continue;
                        const binding = statement.scope.getBinding(specifier.node.local.name);
                        if (binding && binding.referencePaths.every(isInType)) specifier.remove();
                    }
                }
            },
        },
    };
}

/** The worker: compile the files it is sent with Babel, for the engine in its `workerData`. */
async function babelWorker() {
    const engine = workerData.engine;
    const { transformSync } = await import("@babel/core");
    const { default: presetTypescript } = await import("@babel/preset-typescript");
    const { default: preset } = engine === "graaljs"
        ? await import("./babel-preset-graaljs/index.mjs") : await import("./babel-preset-rhino/index.mjs");

    parentPort.once("message", (/** @type {Job} */ { sources, sourceMaps, inlineSources }) => {
        /** @type {Result} */
        const result = { outputs: [], errors: [] };
        for (const { fileName, text, outFile, module, commonJs } of sources) {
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
                    plugins: [elideTypeOnlyImports],
                    // Presets run last to first: types are stripped before the engine's preset.
                    presets: [engine === "graaljs" ? [preset, { commonJs }] : preset, presetTypescript],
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

    // Which engines the project is built for decides the workers, so read its `ccRhino` options first (the tsconfig
    // itself, as the options are not inherited through `extends`).
    const tsconfigPath = path.resolve(process.argv[projectIndex + 1]);
    const targets = readTargets(tsconfigPath);

    // Start the workers first: they load Babel while we load tsc.
    const workers = targets.map((target) => {
        const worker = new Worker(new URL(import.meta.url), { workerData: { engine: target.engine } });
        /** @type {Promise<Result>} */
        const result = new Promise((resolve, reject) => {
            worker.once("message", resolve);
            worker.once("error", reject);
            worker.once("exit", (code) => reject(new Error(`The Babel worker exited with code ${code}`)));
        });
        // Unexpected failures surface when awaited, not as an unhandled rejection before that.
        result.catch(() => {});
        return { worker, result };
    });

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
    if (targets.length > 1 && !options.outDir) {
        process.stderr.write(`${tsconfigPath}: ccRhino.graaljsOutDir needs an outDir\n`);
        process.exit(1);
    }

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
            const commonJs = file.statements.some((statement) => isCommonJsForm(ts, statement));
            jobs.push({ fileName: file.fileName, text: file.text, outFile, module: ts.isExternalModule(file), commonJs });
            sourceFiles.set(jobs[jobs.length - 1], file);
        }
    }
    const sourceMaps = options.inlineSourceMap ? "inline" : options.sourceMap ? true : false;
    // Each engine's files go to its output directory, at the same place below it.
    const outDirOf = (target) => target.outDir ?? options.outDir;
    const moveTo = (target, fileName) => target.outDir === undefined ? fileName
        : path.join(target.outDir, path.relative(options.outDir, fileName));
    targets.forEach((target, i) => workers[i].worker.postMessage(/** @type {Job} */ ({
        sources: jobs.map((job) => ({ ...job, outFile: moveTo(target, job.outFile) })),
        sourceMaps,
        inlineSources: options.inlineSources === true,
    })));

    // Type-check meanwhile.
    const diagnostics = [...ts.getPreEmitDiagnostics(program)];

    // TypeScript's CommonJS module forms: rejected where the project asks for ES module syntax only.
    if (config.raw?.ccRhino?.esModuleSyntaxOnly === true) {
        for (const file of sources) {
            for (const statement of file.statements) {
                if (ts.isImportEqualsDeclaration(statement) && isCommonJsForm(ts, statement)) {
                    diagnostics.push(error(file, statement,
                        "Use ES module syntax: `import x from \"m\"` (or `import * as x`, `import { a } from \"m\"`) " +
                        "instead of `import x = require(\"m\")`."));
                } else if (ts.isExportAssignment(statement) && statement.isExportEquals) {
                    diagnostics.push(error(file, statement, ES_EXPORTS_HINT + " instead of `export = …`."));
                }
            }
            const checker = program.getTypeChecker();
            for (const node of commonJsExportAssignments(ts, checker, file)) {
                diagnostics.push(error(file, node, ES_EXPORTS_HINT + " instead of assigning `module.exports` / " +
                    "`exports`."));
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

    const outputs = [];
    for (const [i, target] of targets.entries()) {
        const result = await workers[i].result;
        outputs.push(...result.outputs);
        diagnostics.push(...result.errors.map((message) => error(undefined, undefined, message)));
        for (const [fileName, text] of extraOutputs) outputs.push([moveTo(target, fileName), text]);
    }

    const failed = diagnostics.some((d) => d.category === ts.DiagnosticCategory.Error);
    report(ts.sortAndDeduplicateDiagnostics(diagnostics));
    if (!failed || !options.noEmitOnError) {
        for (const [fileName, text] of outputs) {
            fs.mkdirSync(path.dirname(fileName), { recursive: true });
            fs.writeFileSync(fileName, text);
        }
        // Data files that belong to the program (the ROM's service units) are copied as they are.
        if (config.raw?.ccRhino?.copyJson === true && options.outDir && options.rootDir) {
            for (const target of targets) copyJson(options.rootDir, outDirOf(target));
        }
    }
    process.exit(failed ? 1 : 0);
}

/**
 * The engines the project at `tsconfigPath` is built for, from its `ccRhino` options: `engine` for `outDir` (whose
 * target has no `outDir` of its own), then a GraalJS target for `graaljsOutDir`.
 *
 * @returns {Target[]}
 */
function readTargets(tsconfigPath) {
    let raw;
    try {
        raw = JSON.parse(stripJsonComments(fs.readFileSync(tsconfigPath, "utf8")));
    } catch {
        // tsc reports an unreadable tsconfig itself.
        return [{ engine: "graaljs", outDir: undefined }];
    }
    const ccRhino = raw?.ccRhino ?? {};
    const engine = ccRhino.engine ?? (typeof ccRhino.graaljsOutDir === "string" ? "rhino" : "graaljs");
    if (!ENGINES.includes(engine)) {
        process.stderr.write(`${tsconfigPath}: ccRhino.engine must be one of ${ENGINES.join(", ")}, not ${JSON.stringify(engine)}\n`);
        process.exit(1);
    }
    /** @type {Target[]} */
    const targets = [{ engine, outDir: undefined }];
    if (typeof ccRhino.graaljsOutDir === "string") {
        if (engine === "graaljs") {
            process.stderr.write(`${tsconfigPath}: ccRhino.graaljsOutDir is for a project whose engine is rhino\n`);
            process.exit(1);
        }
        targets.push({ engine: "graaljs", outDir: path.resolve(path.dirname(tsconfigPath), ccRhino.graaljsOutDir) });
    }
    return targets;
}

/** A tsconfig's text without comments and trailing commas (tsconfig files are JSONC). */
function stripJsonComments(text) {
    let out = "";
    for (let i = 0; i < text.length; i++) {
        const c = text[i];
        if (c === '"') {
            let j = i + 1;
            while (j < text.length && text[j] !== '"') j += text[j] === "\\" ? 2 : 1;
            out += text.slice(i, j + 1);
            i = j;
        } else if (c === "/" && text[i + 1] === "/") {
            while (i < text.length && text[i] !== "\n") i++;
            out += "\n";
        } else if (c === "/" && text[i + 1] === "*") {
            i = text.indexOf("*/", i + 2) + 1;
        } else {
            out += c;
        }
    }
    return out.replace(/,(\s*[}\]])/g, "$1");
}

/** Whether a top-level statement is one of TypeScript's CommonJS forms: `import x = require("m")` or `export = x`. */
function isCommonJsForm(ts, statement) {
    return (ts.isImportEqualsDeclaration(statement) && ts.isExternalModuleReference(statement.moduleReference))
        || (ts.isExportAssignment(statement) && statement.isExportEquals === true);
}

/**
 * The CommonJS export assignments in a file: `module.exports = …`, `module.exports.x = …`, `exports.x = …`,
 * `exports = …` (also compound, e.g. `+=`), where `module` / `exports` are not declared by the file itself. Code in
 * strings (programs a test writes to disk) is not code here.
 */
function commonJsExportAssignments(ts, checker, file) {
    const found = [];
    const isGlobal = (identifier, name) => {
        if (!ts.isIdentifier(identifier) || identifier.text !== name) return false;
        const symbol = checker.getSymbolAtLocation(identifier);
        return !symbol?.declarations?.some((declaration) => !declaration.getSourceFile().isDeclarationFile);
    };
    const isExportsTarget = (target) => {
        if (isGlobal(target, "exports")) return true;
        if (ts.isPropertyAccessExpression(target) || ts.isElementAccessExpression(target)) {
            const object = target.expression;
            if (isGlobal(object, "exports")) return true;
            if (ts.isPropertyAccessExpression(target) && target.name.text === "exports" && isGlobal(object, "module")) {
                return true;
            }
            return (ts.isPropertyAccessExpression(object) && object.name.text === "exports"
                && isGlobal(object.expression, "module"));
        }
        return false;
    };
    const visit = (node) => {
        if (ts.isBinaryExpression(node) && node.operatorToken.kind >= ts.SyntaxKind.FirstAssignment
            && node.operatorToken.kind <= ts.SyntaxKind.LastAssignment && isExportsTarget(node.left)) {
            found.push(node);
        }
        ts.forEachChild(node, visit);
    };
    visit(file);
    return found;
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
