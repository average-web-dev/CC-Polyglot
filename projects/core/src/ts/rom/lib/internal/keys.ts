// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/keys.ts — decoding terminal input (the characters and escape sequences a TTY delivers) into
// keyboard events (like the browser's KeyboardEvent: `type`, `key`, `code`, `repeat`, `ctrlKey` …) and mouse events.
// Used by the tty streams ('keydown' / 'keyup'), readline, tty.decodeInput and Term.
//
// Keys arrive in two encodings: the legacy one (text as typed, xterm sequences for cursor and function keys; only
// presses, `code` guessed from a US keyboard) and the kitty keyboard protocol, once a program asked for it with
// CSI.pushKeyboardFlags (`CSI code;modifiers:event;text u`: presses, repeats and releases of every key, with its
// physical key as `code`). Both decode to the same events.
//
// The decoding is Java's (`internal/input`, KeyDecoder), shared with the other languages (Q21 of 20.L); this module
// holds the constants and the JS side of the decoder for input in pieces.

import { MS_PER_TICK } from '/rom/lib/internal/constants';
import native from 'internal/input';

/**
 * The physical keys (`event.code`, as the browser's KeyboardEvent.code), so code compares against constants, not
 * strings: `if (event.code === Key.ARROW_UP) …`.
 */
export const Key = Object.freeze({
    KEY_A: 'KeyA', KEY_B: 'KeyB', KEY_C: 'KeyC', KEY_D: 'KeyD', KEY_E: 'KeyE', KEY_F: 'KeyF', KEY_G: 'KeyG',
    KEY_H: 'KeyH', KEY_I: 'KeyI', KEY_J: 'KeyJ', KEY_K: 'KeyK', KEY_L: 'KeyL', KEY_M: 'KeyM', KEY_N: 'KeyN',
    KEY_O: 'KeyO', KEY_P: 'KeyP', KEY_Q: 'KeyQ', KEY_R: 'KeyR', KEY_S: 'KeyS', KEY_T: 'KeyT', KEY_U: 'KeyU',
    KEY_V: 'KeyV', KEY_W: 'KeyW', KEY_X: 'KeyX', KEY_Y: 'KeyY', KEY_Z: 'KeyZ',
    DIGIT_0: 'Digit0', DIGIT_1: 'Digit1', DIGIT_2: 'Digit2', DIGIT_3: 'Digit3', DIGIT_4: 'Digit4', DIGIT_5: 'Digit5',
    DIGIT_6: 'Digit6', DIGIT_7: 'Digit7', DIGIT_8: 'Digit8', DIGIT_9: 'Digit9',
    MINUS: 'Minus', EQUAL: 'Equal', BRACKET_LEFT: 'BracketLeft', BRACKET_RIGHT: 'BracketRight',
    BACKSLASH: 'Backslash', SEMICOLON: 'Semicolon', QUOTE: 'Quote', BACKQUOTE: 'Backquote', COMMA: 'Comma',
    PERIOD: 'Period', SLASH: 'Slash', SPACE: 'Space',
    ENTER: 'Enter', TAB: 'Tab', BACKSPACE: 'Backspace', ESCAPE: 'Escape',
    ARROW_UP: 'ArrowUp', ARROW_DOWN: 'ArrowDown', ARROW_LEFT: 'ArrowLeft', ARROW_RIGHT: 'ArrowRight',
    HOME: 'Home', END: 'End', PAGE_UP: 'PageUp', PAGE_DOWN: 'PageDown', INSERT: 'Insert', DELETE: 'Delete',
    F1: 'F1', F2: 'F2', F3: 'F3', F4: 'F4', F5: 'F5', F6: 'F6', F7: 'F7', F8: 'F8', F9: 'F9', F10: 'F10', F11: 'F11',
    F12: 'F12', F13: 'F13', F14: 'F14', F15: 'F15', F16: 'F16', F17: 'F17', F18: 'F18', F19: 'F19', F20: 'F20',
    F21: 'F21', F22: 'F22', F23: 'F23', F24: 'F24', F25: 'F25',
    NUMPAD_0: 'Numpad0', NUMPAD_1: 'Numpad1', NUMPAD_2: 'Numpad2', NUMPAD_3: 'Numpad3', NUMPAD_4: 'Numpad4',
    NUMPAD_5: 'Numpad5', NUMPAD_6: 'Numpad6', NUMPAD_7: 'Numpad7', NUMPAD_8: 'Numpad8', NUMPAD_9: 'Numpad9',
    NUMPAD_DECIMAL: 'NumpadDecimal', NUMPAD_DIVIDE: 'NumpadDivide', NUMPAD_MULTIPLY: 'NumpadMultiply',
    NUMPAD_SUBTRACT: 'NumpadSubtract', NUMPAD_ADD: 'NumpadAdd', NUMPAD_ENTER: 'NumpadEnter', NUMPAD_EQUAL: 'NumpadEqual',
    SHIFT_LEFT: 'ShiftLeft', SHIFT_RIGHT: 'ShiftRight', CONTROL_LEFT: 'ControlLeft', CONTROL_RIGHT: 'ControlRight',
    ALT_LEFT: 'AltLeft', ALT_RIGHT: 'AltRight', META_LEFT: 'MetaLeft', META_RIGHT: 'MetaRight',
    CAPS_LOCK: 'CapsLock', SCROLL_LOCK: 'ScrollLock', NUM_LOCK: 'NumLock', PRINT_SCREEN: 'PrintScreen',
    PAUSE: 'Pause', CONTEXT_MENU: 'ContextMenu',
    /** A key whose physical position is not known (a character a US keyboard cannot type). */
    UNIDENTIFIED: 'Unidentified',
} as const);

/** The kinds of input tty.decodeInput() returns (`input.type`). */
export const InputType = Object.freeze({ KEY_DOWN: 'keydown', KEY_UP: 'keyup', MOUSE: 'mouse', PASTE: 'paste' } as const);

/** What a mouse report says happened (`input.action`). */
export const MouseAction = Object.freeze({
    PRESS: 'press', RELEASE: 'release', DRAG: 'drag', MOVE: 'move', SCROLL: 'scroll',
} as const);

/** The mouse buttons (`input.button`). */
export const MouseButton = Object.freeze({ LEFT: 'left', MIDDLE: 'middle', RIGHT: 'right' } as const);

/** The modifier keys, which type nothing on their own. */
const MODIFIER_KEYS: Record<string, true> = {
    [Key.SHIFT_LEFT]: true, [Key.SHIFT_RIGHT]: true, [Key.CONTROL_LEFT]: true, [Key.CONTROL_RIGHT]: true,
    [Key.ALT_LEFT]: true, [Key.ALT_RIGHT]: true, [Key.META_LEFT]: true, [Key.META_RIGHT]: true,
};

/** Whether `code` is a modifier key (Shift, Control, Alt, Meta). */
export function isModifierKey(code: string): boolean {
    return MODIFIER_KEYS[code] === true;
}

/** How to read the input: whether the terminal reports the mouse in pixels (SGR-Pixels, `CSI ? 1016 h`). */
export interface DecodeOptions {
    mousePixels?: boolean;
}

/** The native's event as the public type: a mouse event without a button has `button: undefined`. */
function fromNative(input: InputEvent): TtyInput {
    if (input.type === InputType.MOUSE && input.button === null) {
        return { ...input, button: undefined };
    }
    return input as TtyInput;
}

function fromNativeAll(inputs: InputEvent[]): TtyInput[] {
    let out: TtyInput[] = new Array(inputs.length);
    for (let i = 0; i < inputs.length; i++) out[i] = fromNative(inputs[i]!);
    return out;
}

// ── Input in pieces ──────────────────────────────────────────────────────────────

/**
 * How long a reader waits for the rest of a sequence that a chunk of input ended in, before it takes what came as it
 * is (a lone ESC is then the Escape key, as on terminals: vim's ttimeoutlen): one game tick.
 */
export const SEQUENCE_TIMEOUT_TICKS = 1;
export const SEQUENCE_TIMEOUT_MS = SEQUENCE_TIMEOUT_TICKS * MS_PER_TICK;

/**
 * Whether the input at `data[i]` may be a sequence whose rest has not arrived yet: 'sequence' for an ESC at the end, a
 * CSI / SS3 sequence or a mouse report without its final character; 'paste' for a bracketed paste without its end.
 */
export function incompleteAt(data: string, i: number): 'sequence' | 'paste' | undefined {
    return native.incomplete(i === 0 ? data : data.slice(i));
}

/**
 * A decoder for input that may arrive in pieces (a virtual TTY or a pipe that another program writes, unlike a
 * device's TTY, which gets every key whole): an incomplete sequence at the end of a chunk is held back until the next
 * chunk completes it. A reader takes it as it is with flush() once nothing came for SEQUENCE_TIMEOUT_MS; a bracketed
 * paste is held until its end.
 */
export class InputDecoder {
    #pending = '';

    /** The inputs in what was held back followed by `data`; an incomplete sequence at the end is held back. */
    feed(data: string, options: DecodeOptions = {}): TtyInput[] {
        let batch = native.decodeComplete(this.#pending + data, options);
        this.#pending = batch.rest;
        return fromNativeAll(batch.inputs);
    }

    /** What is held back ('' for nothing). */
    get pending(): string {
        return this.#pending;
    }

    /** Whether what is held back is a sequence to stop waiting for (not a paste, which waits for its end). */
    get timesOut(): boolean {
        return this.#pending !== '' && native.incomplete(this.#pending) !== 'paste';
    }

    /** Take what is held back as it is. */
    flush(options: DecodeOptions = {}): TtyInput[] {
        let text = this.#pending;
        this.#pending = '';
        return decodeInput(text, options);
    }
}

/**
 * The first input in `data` and how many characters it takes, or undefined for no data (for readers that take one
 * input at a time, like Term.readInput, without decoding the rest each time).
 */
export function decodeFirst(data: string, options: DecodeOptions = {}): [TtyInput, number] | undefined {
    let first = native.decodeFirst(data, options);
    return first === undefined ? undefined : [fromNative(first.input), data.length - first.rest.length];
}

/** Whether `data` holds an SGR mouse report (the encoding that may be in pixels). */
export function hasSgrMouse(data: string): boolean {
    return data.includes('\x1b[<');
}

/**
 * Decode terminal input into keyboard, mouse and paste events, in order (the counterpart of tty.CSI).
 * `options.mousePixels`: the terminal reports the mouse in pixels (`CSI.mouse(true, { pixels: true })`).
 */
export function decodeInput(data: string, options: DecodeOptions = {}): TtyInput[] {
    return data.length === 0 ? [] : fromNativeAll(native.decode(data, options));
}

/**
 * Terminal input with kitty-encoded keys rewritten as a terminal without the protocol would send them: presses as
 * text and xterm sequences, releases dropped; everything else (text, legacy sequences, mouse reports) unchanged. So
 * readers of raw input ('data', readChar, …) see what Node programs expect, whichever encoding the terminal uses.
 */
export function toLegacy(data: string): string {
    return data.indexOf('\x1b[') < 0 ? data : native.toLegacy(data);
}

/** Remove mouse reports and the brackets of pastes from terminal input (for readers that only want text, like Term). */
export function stripMouse(data: string): string {
    return data.indexOf('\x1b[') < 0 ? data : native.stripMouse(data);
}
