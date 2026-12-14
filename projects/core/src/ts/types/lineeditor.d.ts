// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `internal/lineeditor` — readline's line editor (Java's LineEditor), shared by the ROM's readline of every language.
// Engine-internal: programs use readline. Hand-written (the Java class `LineEditorAPI` carries no `@cc.module` tag);
// every function is plain computation. A record's missing value is `null` here.

interface LineEditorOptions {
    /** Default "> ". */
    prompt?: string;
    /** The output's width; none by default. */
    columns?: number;
    tabSize?: number;
    crlfDelay?: number;
}

/** What a key did: write `output`, then act. */
interface LineEditorStep {
    output: string;
    action: "none" | "accept" | "close" | "interrupt" | "complete" | "previous" | "next";
    /** For "accept", the line; for "complete", the line before the cursor. */
    line: string | null;
    /** For "accept", the typed text after the line ending, to `type` once the line is handed on. */
    rest: string | null;
    /** For "complete", whether the key before was a Tab too. */
    repeated: boolean;
}

/** A key press; any field may be missing. */
type LineEditorKey = Partial<Pick<TtyKeyInput, "code" | "key" | "sequence" | "ctrlKey" | "altKey" | "shiftKey" | "metaKey">>;

interface LineEditor {
    getLine(): string;
    setLine(line: string): void;
    getCursor(): number;
    setCursor(cursor: number): void;
    getHistoryIndex(): number;
    setHistoryIndex(index: number): void;
    getPrompt(): string;
    setPrompt(prompt: string): void;
    /** The output's width, 0 for none. */
    setColumns(columns: number): void;
    getCursorPos(): CursorPos;
    /** Draw the prompt and the line. */
    prompt(preserveCursor: boolean): string;
    refresh(): string;
    /** Move below the line and start a new, empty one. */
    clearLine(): string;
    /** A key press: what it types is inserted. */
    press(key: LineEditorKey, completes: boolean): LineEditorStep;
    /** Typed text, a key or both (`rl.write(data, key)`); a paste is text alone. */
    key(text: string | null | undefined, key: LineEditorKey | null | undefined, completes: boolean): LineEditorStep;
    /** Insert typed text; a line ending accepts the line. */
    type(text: string): LineEditorStep;
    /** Show the previous or next matching history entry (newest first). */
    recall(history: string[], direction: "previous" | "next"): string;
    /** The history with the line added, or null when it is no entry. */
    remember(history: string[], size: number, removeDuplicates: boolean): string[] | null;
    /** Insert the completer's common prefix, or list the candidates on the second Tab. */
    complete(completions: string[], completeOn: string, repeated: boolean): string;
    /** The complete lines of input read without a terminal; the rest is held back. */
    lines(text: string): string[];
    /** What `lines` held back. */
    rest(): string;
}

interface LineEditorAPI {
    create(options: LineEditorOptions): LineEditor;
}

/** Meant for ROM library code (`/rom/lib`). */
declare module "internal/lineeditor" { const lineeditor: LineEditorAPI; export = lineeditor; }
