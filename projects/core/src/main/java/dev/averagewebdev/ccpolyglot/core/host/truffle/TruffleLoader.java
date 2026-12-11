// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host.truffle;

import dev.averagewebdev.ccpolyglot.core.host.IsolatedLoader;

import java.util.List;

/**
 * GraalJS in a class loader of its own ({@link IsolatedLoader}): the jars under {@code META-INF/cc-polyglot/graaljs/}
 * of the NeoForge and Fabric jars, or {@code -Dcc-polyglot.graaljs.classpath} in dev runs. Besides the runtime's
 * package tree ({@code lang.js} without {@code JsProvider}), the Truffle host ({@code core.host.truffle}, this class
 * aside) is defined by it, so that it links against the same GraalJS.
 * <p>
 * {@code :core} only compiles against GraalJS: without the jars (an embedding that does not bundle them) computers
 * cannot boot.
 */
public final class TruffleLoader {
    /** The loader of GraalJS and of the classes that use it. */
    public static final IsolatedLoader GRAALJS = new IsolatedLoader(
        "graaljs", "GraalJS", List.of("org.graalvm.", "com.oracle.truffle.", "com.oracle.svm.")
    ).isolate(TruffleLoader.class.getPackageName(), TruffleLoader.class);

    private TruffleLoader() {
    }
}
