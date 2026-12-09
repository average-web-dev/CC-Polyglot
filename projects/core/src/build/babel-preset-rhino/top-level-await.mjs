// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Top-level await (Phase 18.7a).
//
// A module's top level runs synchronously inside `require` on Rhino, where a program may block: so `await x` outside
// any function becomes `require("async").unwrap(x)`, which blocks until the promise settles and returns its value (or
// throws its reason). The same source then awaits at the top level on both engines: natively on GraalJS, blocking on
// Rhino. A module with top-level await that is required from inside async code fails there, as any blocking call does.
// `for await` at the top level has no blocking form and is refused.

/** @param {import("@babel/core")} babel */
export default function topLevelAwait({ types: t }) {
    return {
        name: "cc-rhino-top-level-await",
        visitor: {
            AwaitExpression(path) {
                if (path.getFunctionParent() !== null) return;
                const unwrap = t.memberExpression(
                    t.callExpression(t.identifier("require"), [t.stringLiteral("async")]),
                    t.identifier("unwrap"));
                path.replaceWith(t.callExpression(unwrap, [path.node.argument]));
            },
            ForOfStatement(path) {
                if (path.node.await && path.getFunctionParent() === null) {
                    throw path.buildCodeFrameError("for await at the top level of a module is not supported on Rhino");
                }
            },
        },
    };
}
