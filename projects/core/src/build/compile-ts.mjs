// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Compile a TypeScript project for the computers' JS engine (GraalJS): type-check it with tsc, emit it with Babel.
//
// - tsc type-checks the project (its tsconfig's compiler options, without emitting anything: the ROM's tsconfig sets
//   `noEmit`, so that a plain `tsc -p` or an editor only checks).
// - Babel compiles every source file of the project on its own: @babel/preset-typescript strips the types and that is
//   all, the output is native ES modules with no lowering and no helpers (./babel-preset-graaljs). A file using
//   TypeScript's CommonJS forms (`import x = require()`, `export =`) becomes CommonJS, which GraalJS loads through its
//   CommonJS face.
//
// tsc and Babel run in parallel: Babel in a worker thread, which starts loading Babel right away and compiles the files
// as soon as tsc has parsed the project, while tsc checks it.
//
// Output files go where tsc would put them (`outDir` / `rootDir`), with source maps if the tsconfig asks for them
// (`sourceMap` or `inlineSourceMap`, mapping straight to the .ts sources). As with tsc, `noEmitOnError` writes nothing
// when there are errors.
//
// Projects write ES module syntax (`import fs from "fs"`, `export function main…`). TypeScript's CommonJS forms
// (`import x = require("x")`, `export =`) and assignments to `module.exports` / `exports` still compile, unless the
// tsconfig opts out of them with a top-level `"ccPolyglot": { "esModuleSyntaxOnly": true }` (the ROM and the tests do;
// the option is not inherited through `extends`). `"ccPolyglot": { "copyJson": true }` also copies the project's `.json` files (the ROM's service units).
//
// Two more `ccPolyglot` options for the ROM: `commandManifest` (a path below `outDir`) writes the command metadata of
// every program that exports `const command = defineCommand({…})` as JSON (see `commandManifest` below), and `assets`
// (paths below `rootDir`) copies those files or directories unchanged to `outDir`. `manModules`
// (`{ "references": <dir>, "pages": { <page below rootDir>: <native module id> } }`) completes the hand-written man
// pages of ROM modules among the assets: each named page gets the reference part generated from its native module's
// declarations (`<references>/<id>.md`, written by :common:generateTsTypes), before its `## See also` section if it
// has one, else at its end.
//
// Usage: npx tsx src/build/compile-ts.mjs --project <tsconfig.json>

import fs from "node:fs";
import path from "node:path";
import process from "node:process";
import { Worker, isMainThread, parentPort } from "node:worker_threads";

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
 * @typedef {{ sources: Source[], sourceMaps: boolean | "inline", inlineSources: boolean }} Job
 * @typedef {{ outputs: [string, string][], errors: string[] }} Result Output files with their contents.
 */

/**
 * Drops import specifiers that are only used as types (tsc's import elision). Babel 8's TypeScript preset only removes
 * those marked `type`; a type name left in an import is a link error in a native ES module. The import itself stays (as `import "m"`), so the module is still loaded.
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

/** The worker: compile the files it is sent with Babel. */
async function babelWorker() {
    const { transformSync } = await import("@babel/core");
    const { default: presetTypescript } = await import("@babel/preset-typescript");
    const { default: preset } = await import("./babel-preset-graaljs/index.mjs");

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
                    // A file that is not a module (a plain script) runs in the global scope: Babel must not add
                    // top-level declarations to it.
                    sourceType: module ? "module" : "script",
                    plugins: [elideTypeOnlyImports],
                    // Presets run last to first: types are stripped before babel-preset-graaljs runs.
                    presets: [[preset, { commonJs }], presetTypescript],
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

    const tsconfigPath = path.resolve(process.argv[projectIndex + 1]);
    checkRemovedOptions(tsconfigPath);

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
            const commonJs = file.statements.some((statement) => isCommonJsForm(ts, statement));
            jobs.push({ fileName: file.fileName, text: file.text, outFile, module: ts.isExternalModule(file), commonJs });
            sourceFiles.set(jobs[jobs.length - 1], file);
        }
    }
    const sourceMaps = options.inlineSourceMap ? "inline" : options.sourceMap ? true : false;
    worker.postMessage(/** @type {Job} */ ({ sources: jobs, sourceMaps, inlineSources: options.inlineSources === true }));

    // Type-check meanwhile.
    const diagnostics = [...ts.getPreEmitDiagnostics(program)];

    // TypeScript's CommonJS module forms: rejected where the project asks for ES module syntax only.
    if (config.raw?.ccPolyglot?.esModuleSyntaxOnly === true) {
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

    const ccPolyglot = config.raw?.ccPolyglot ?? {};
    /** @type {[string, string | Buffer][]} */
    const extraOutputs = [];
    if (typeof ccPolyglot.commandManifest === "string") {
        const outDir = options.outDir ?? path.dirname(process.argv[projectIndex + 1]);
        const manifest = commandManifest(ts, program.getTypeChecker(),
            jobs.map((job) => ({ ...job, sourceFile: sourceFiles.get(job) })), outDir, diagnostics, error);
        extraOutputs.push([path.join(outDir, ccPolyglot.commandManifest), JSON.stringify(manifest, null, 1) + "\n"]);
    }
    if (Array.isArray(ccPolyglot.assets)) {
        const rootDir = options.rootDir ?? path.dirname(process.argv[projectIndex + 1]);
        const outDir = options.outDir ?? rootDir;
        const manPages = manModulePages(ccPolyglot.manModules, path.dirname(path.resolve(process.argv[projectIndex + 1])));
        const copy = (from) => {
            const stat = fs.statSync(from);
            if (stat.isDirectory()) {
                for (const name of fs.readdirSync(from)) copy(path.join(from, name));
                return;
            }
            const relative = path.relative(rootDir, from).split(path.sep).join("/");
            let contents = fs.readFileSync(from);
            const reference = manPages.get(relative);
            if (reference !== undefined) {
                manPages.delete(relative);
                if (!fs.existsSync(reference)) {
                    diagnostics.push(error(undefined, undefined, `manModules: no generated reference ${reference} for ${relative}`));
                } else {
                    contents = withReference(contents.toString("utf8"), fs.readFileSync(reference, "utf8"));
                }
            }
            extraOutputs.push([path.join(outDir, relative), contents]);
        };
        for (const asset of ccPolyglot.assets) copy(path.join(rootDir, asset));
        for (const page of manPages.keys()) {
            diagnostics.push(error(undefined, undefined, `manModules: the page ${page} is not among the assets`));
        }
    }

    const result = await babelResult;
    const outputs = [...result.outputs, ...extraOutputs];
    diagnostics.push(...result.errors.map((message) => error(undefined, undefined, message)));

    const failed = diagnostics.some((d) => d.category === ts.DiagnosticCategory.Error);
    report(ts.sortAndDeduplicateDiagnostics(diagnostics));
    if (!failed || !options.noEmitOnError) {
        for (const [fileName, text] of outputs) {
            fs.mkdirSync(path.dirname(fileName), { recursive: true });
            fs.writeFileSync(fileName, text);
        }
        // Data files that belong to the program (the ROM's service units) are copied as they are.
        if (config.raw?.ccPolyglot?.copyJson === true && options.outDir && options.rootDir) {
            copyJson(options.rootDir, options.outDir);
        }
    }
    process.exit(failed ? 1 : 0);
}

/**
 * The pages of `ccPolyglot.manModules`: page (below `rootDir`, `/`-separated) → the path of its generated reference.
 *
 * @param {unknown} manModules The option's value.
 * @param {string} configDir The tsconfig's directory, which `references` is relative to.
 * @returns {Map<string, string>}
 */
function manModulePages(manModules, configDir) {
    const pages = new Map();
    if (manModules === undefined) return pages;
    if (typeof manModules?.references !== "string" || typeof manModules?.pages !== "object") {
        throw new Error("ccPolyglot.manModules needs { references: <dir>, pages: { <page>: <module id> } }");
    }
    for (const [page, id] of Object.entries(manModules.pages)) {
        pages.set(page, path.join(configDir, manModules.references, `${id}.md`));
    }
    return pages;
}

/**
 * A hand-written man page with the generated reference part: before its `## See also` section, else at the end.
 *
 * @param {string} page The hand-written Markdown.
 * @param {string} reference The generated Markdown.
 * @returns {string}
 */
function withReference(page, reference) {
    const seeAlso = /^## See also\s*$/m.exec(page);
    if (seeAlso === null) return page.trimEnd() + "\n\n" + reference.trimEnd() + "\n";
    return page.slice(0, seeAlso.index).trimEnd() + "\n\n" + reference.trimEnd() + "\n\n" + page.slice(seeAlso.index);
}

/**
 * Fails on the key `ccRhino`, which became `ccPolyglot` when the mod was renamed (Phase 19.0a). Read from the tsconfig
 * itself, as the options are not inherited through `extends`.
 */
function checkRemovedOptions(tsconfigPath) {
    let raw;
    try {
        raw = JSON.parse(stripJsonComments(fs.readFileSync(tsconfigPath, "utf8")));
    } catch {
        // tsc reports an unreadable tsconfig itself.
        return;
    }
    if (raw?.ccRhino !== undefined) {
        process.stderr.write(`${tsconfigPath}: the option ccRhino was renamed to ccPolyglot.\n`);
        process.exit(1);
    }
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
