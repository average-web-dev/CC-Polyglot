// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccrhino.core;

import dev.averagewebdev.ccrhino.core.apis.http.options.Action;
import dev.averagewebdev.ccrhino.core.apis.http.options.AddressRule;
import dev.averagewebdev.ccrhino.core.apis.http.options.ProxyType;

import java.util.List;
import java.util.OptionalInt;

/**
 * Config options for CC: Rhino's runtime.
 */
public final class CoreConfig {
    // TODO: Ideally this would be an instance in {@link ComputerContext}, but sharing this everywhere it needs to be is
    //  tricky.

    private CoreConfig() {
    }

    public static int maximumFilesOpen = 128;
    public static int jsInstructionThreshold = 10_000;
    /**
     * Maximum number of interpreted JS call frames; deeper recursion throws a catchable error. Rhino only: GraalJS is
     * bounded by the thread's stack (a catchable {@code RangeError}, Phase 18.6).
     */
    public static int jsMaxStackDepth = 2_000;
    /** Maximum length (in UTF-16 units) of a JS string ({@code +}, {@code repeat}, {@code join}, {@code JSON.stringify}, …). */
    public static int jsMaxStringLength = 32 * 1024 * 1024;
    /**
     * Maximum size in bytes of a JS {@code ArrayBuffer} (including the buffers behind typed arrays; on GraalJS also
     * resizable buffers' {@code maxByteLength}, {@code SharedArrayBuffer} and {@code transfer}).
     */
    public static int jsMaxArrayBufferSize = 64 * 1024 * 1024;
    /**
     * How many characters a pipe buffers before its writers are held back (a stream's write() returns false, a
     * blocking writer waits); a pipe never holds more than {@code 4 ×} this (further writes are dropped).
     */
    public static int pipeCapacity = 64 * 1024;
    /** How many processes a computer on GraalJS may run at once ({@code spawn} fails with {@code EAGAIN} beyond). */
    public static int maxProcesses = 64;
    /** The number of virtual consoles of an advanced (colour) computer; normal computers have one. */
    public static int advancedConsoles = 4;
    /** How many lines that scrolled off the top each virtual console keeps (Shift+PageUp); 0 keeps none. */
    public static int scrollbackLines = 500;
    public static String defaultComputerSettings = "";

    public static boolean httpEnabled = true;
    public static boolean httpWebsocketEnabled = true;
    public static List<AddressRule> httpRules = List.of(
        AddressRule.parse("$private", OptionalInt.empty(), Action.DENY.toPartial()),
        AddressRule.parse("*", OptionalInt.empty(), Action.ALLOW.toPartial())
    );
    public static int httpMaxRequests = 16;
    public static int httpMaxWebsockets = 4;
    public static int httpDownloadBandwidth = 32 * 1024 * 1024;
    public static int httpUploadBandwidth = 32 * 1024 * 1024;
    public static ProxyType httpProxyType = ProxyType.HTTP;
    public static String httpProxyHost = "";
    public static int httpProxyPort = 8080;
    public static String httpProxyUsername = "";
    public static String httpProxyPassword = "";
}
