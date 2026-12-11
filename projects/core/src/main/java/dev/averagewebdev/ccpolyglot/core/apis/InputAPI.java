// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.tty.KeyDecoder;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The engine-internal {@code internal/input} module: terminal input decoded into keyboard, mouse and paste events
 * ({@link KeyDecoder}), shared by the ROM's {@code internal/keys} of every language (Q21 of 20.L). Plain computation,
 * none blocks. Text arguments and results are whole strings, so no index depends on how a language counts.
 * <p>
 * The types are hand-written in {@code types/input.d.ts}, not generated.
 */
public class InputAPI implements IComputerAPI {
    @Override
    public String[] getNames() {
        return new String[]{ "internal/input" };
    }

    /**
     * @param mousePixels Whether the terminal reports the mouse in pixels (SGR-Pixels): SGR reports are then pixels.
     */
    public record DecodeOptions(@Nullable Boolean mousePixels) {
    }

    private static boolean mousePixels(Optional<DecodeOptions> options) {
        return options.map(o -> Boolean.TRUE.equals(o.mousePixels())).orElse(false);
    }

    /**
     * Decode terminal input into keyboard, mouse and paste events, in order.
     *
     * @param data    The input.
     * @param options How to read it.
     * @return The events.
     */
    @ScriptFunction
    public final List<KeyDecoder.Input> decode(String data, Optional<DecodeOptions> options) {
        return KeyDecoder.decode(data, mousePixels(options));
    }

    /**
     * Decode the complete part of input that may arrive in pieces: an incomplete sequence at the end is held back.
     *
     * @param data    The input.
     * @param options How to read it.
     * @return The events, and the rest held back.
     */
    @ScriptFunction
    public final KeyDecoder.Batch decodeComplete(String data, Optional<DecodeOptions> options) {
        return KeyDecoder.decodeComplete(data, mousePixels(options));
    }

    /**
     * The first event of the input, and what follows it.
     *
     * @param data    The input.
     * @param options How to read it.
     * @return The event and the rest, or nothing for no input.
     */
    @ScriptFunction
    public final Optional<KeyDecoder.Decoded> decodeFirst(String data, Optional<DecodeOptions> options) {
        return Optional.ofNullable(KeyDecoder.decodeFirst(data, mousePixels(options)));
    }

    /**
     * Whether the input starts with a sequence whose rest may not have arrived yet.
     *
     * @param data The input.
     * @return {@code "sequence"}, {@code "paste"}, or nothing.
     */
    @ScriptFunction
    public final Optional<String> incomplete(String data) {
        return Optional.ofNullable(KeyDecoder.incomplete(data));
    }

    /**
     * The input with kitty-encoded keys rewritten in the legacy encoding (releases dropped).
     *
     * @param data The input.
     * @return The rewritten input.
     */
    @ScriptFunction
    public final String toLegacy(String data) {
        return KeyDecoder.toLegacy(data);
    }

    /**
     * The input without mouse reports, pastes without their brackets.
     *
     * @param data The input.
     * @return The text.
     */
    @ScriptFunction
    public final String stripMouse(String data) {
        return KeyDecoder.stripMouse(data);
    }
}
