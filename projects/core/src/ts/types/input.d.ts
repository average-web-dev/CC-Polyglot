// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `internal/input` — terminal input decoded into keyboard, mouse and paste events (Java's KeyDecoder), shared by the
// ROM's internal/keys of every language. Engine-internal: programs use tty.decodeInput, the tty streams and Term.
// Hand-written (the Java class `InputAPI` carries no `@cc.module` tag); every function is plain computation. Strings
// go in and out whole: no index depends on how a language counts. A mouse event's `button` is `null` here where the
// public type has `undefined`.

interface InputDecodeOptions {
    /** The terminal reports the mouse in pixels (SGR-Pixels): SGR reports are pixels. */
    mousePixels?: boolean;
}

/** A decoded input as the native returns it. */
type InputEvent = TtyKeyInput | (Omit<TtyMouseInput, "button"> & { button: TtyMouseButton | null }) | TtyPasteInput;

interface InputAPI {
    /** Every event in `data`, in order. */
    decode(data: string, options?: InputDecodeOptions): InputEvent[];
    /** The events before an incomplete sequence at the end of `data`, which is held back as `rest`. */
    decodeComplete(data: string, options?: InputDecodeOptions): { inputs: InputEvent[]; rest: string };
    /** The first event in `data` and what follows it; undefined for no data. */
    decodeFirst(data: string, options?: InputDecodeOptions): { input: InputEvent; rest: string } | undefined;
    /** Whether `data` starts with a sequence whose rest may not have arrived yet. */
    incomplete(data: string): "sequence" | "paste" | undefined;
    /** Kitty-encoded keys rewritten as a terminal without the protocol sends them; releases dropped. */
    toLegacy(data: string): string;
    /** Mouse reports removed, pastes without their brackets. */
    stripMouse(data: string): string;
}

/** Meant for ROM library code (`/rom/lib`). */
declare module "internal/input" { const input: InputAPI; export = input; }
