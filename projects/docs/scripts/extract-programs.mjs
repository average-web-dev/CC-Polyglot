// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The programs of the reference: every program of the ROM's command manifest (/rom/commands.json, built from each
// program's `defineCommand`), every builtin of bash (the `defineCommand` literals of internal/shell/builtins.ts) and
// the Markdown of their man pages, as one JSON file the site turns into a page per program.
//
// Usage: node extract-programs.mjs <ROM build (romData)> <builtins.ts> <output json>

import ts from 'typescript';
import fs from 'node:fs';
import path from 'node:path';
import process from 'node:process';

const [romData, builtinsFile, outFile] = process.argv.slice(2).map((p) => path.resolve(p));
const manifest = JSON.parse(fs.readFileSync(path.join(romData, 'rom', 'commands.json'), 'utf8'));
const manDir = path.join(romData, 'rom', 'man');

/** Where a program lives says who has it: turtles, command computers, or every computer. */
function kindOf(programPath) {
    if (programPath.startsWith('/rom/bin/turtle/')) return 'turtle';
    if (programPath.startsWith('/rom/bin/command/')) return 'command';
    if (programPath.startsWith('/rom/games/')) return 'game';
    if (programPath.startsWith('/rom/os/sbin/')) return 'service';
    return 'program';
}

function manPage(name) {
    const file = path.join(manDir, `${name}.md`);
    return fs.existsSync(file) ? fs.readFileSync(file, 'utf8') : undefined;
}

/**
 * The literal value of an expression of the builtins' definitions: strings (also joined with +), numbers, booleans,
 * arrays and objects. Anything else (a completion function) is left out.
 */
function literal(node) {
    while (ts.isParenthesizedExpression(node) || ts.isAsExpression(node) || ts.isSatisfiesExpression(node)) node = node.expression;
    if (ts.isStringLiteral(node) || ts.isNoSubstitutionTemplateLiteral(node)) return node.text;
    if (ts.isNumericLiteral(node)) return Number(node.text);
    if (node.kind === ts.SyntaxKind.TrueKeyword) return true;
    if (node.kind === ts.SyntaxKind.FalseKeyword) return false;
    if (ts.isPrefixUnaryExpression(node) && node.operator === ts.SyntaxKind.MinusToken) return -literal(node.operand);
    if (ts.isBinaryExpression(node) && node.operatorToken.kind === ts.SyntaxKind.PlusToken) {
        const left = literal(node.left);
        const right = literal(node.right);
        return left === undefined || right === undefined ? undefined : left + right;
    }
    if (ts.isArrayLiteralExpression(node)) return node.elements.map(literal).filter((v) => v !== undefined);
    if (ts.isObjectLiteralExpression(node)) {
        const object = {};
        for (const property of node.properties) {
            if (!ts.isPropertyAssignment(property)) continue;
            const value = literal(property.initializer);
            if (value !== undefined) object[property.name.getText().replace(/^['"]|['"]$/g, '')] = value;
        }
        return object;
    }
    return undefined;
}

/** The builtins' definitions: every top-level `const x = defineCommand({…})` of builtins.ts. */
function builtinDefinitions() {
    const source = ts.createSourceFile(builtinsFile, fs.readFileSync(builtinsFile, 'utf8'), ts.ScriptTarget.Latest, true);
    const definitions = [];
    for (const statement of source.statements) {
        if (!ts.isVariableStatement(statement)) continue;
        for (const declaration of statement.declarationList.declarations) {
            const call = declaration.initializer;
            if (call === undefined || !ts.isCallExpression(call) || call.expression.getText() !== 'defineCommand') continue;
            const definition = literal(call.arguments[0]);
            if (definition?.name !== undefined) definitions.push(definition);
        }
    }
    return definitions;
}

const programs = [];
for (const [programPath, { definition }] of Object.entries(manifest)) {
    const name = definition.name ?? path.posix.basename(programPath);
    programs.push({ name, path: programPath, kind: kindOf(programPath), definition, man: manPage(name) });
}
for (const definition of builtinDefinitions()) {
    if (programs.some((program) => program.name === definition.name)) {
        throw new Error(`The builtin ${definition.name} has the name of a program: the reference needs a page for each.`);
    }
    programs.push({ name: definition.name, kind: 'builtin', definition, man: manPage(definition.name) });
}
programs.sort((a, b) => a.name.localeCompare(b.name));

// A man page belongs to a program or builtin; lib/ holds the modules' pages.
const orphans = fs.readdirSync(manDir).filter((file) => file.endsWith('.md'))
    .map((file) => file.slice(0, -3)).filter((name) => !programs.some((program) => program.name === name));

fs.mkdirSync(path.dirname(outFile), { recursive: true });
fs.writeFileSync(outFile, JSON.stringify({ programs, orphans }, null, 1) + '\n');
console.log(`${programs.length} programs and builtins${orphans.length > 0 ? `; man pages without a program: ${orphans.join(', ')}` : ''}.`);
