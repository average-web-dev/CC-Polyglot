// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `util` — the parts of Node's util that are meaningful here (ROM module /rom/lib/util).

interface InspectOptions {
    /** Include non-enumerable properties (default false). */
    showHidden?: boolean;
    /** How many levels to recurse into (default 2; null or Infinity: all). */
    depth?: number | null;
    /** Colour the output with ANSI codes (inspect.styles, default false; console turns it on for colour TTYs). */
    colors?: boolean;
    /** Call `value[util.inspect.custom](depth, options, inspect)` when present (default true). */
    customInspect?: boolean;
    showProxy?: boolean;
    /** Array / Set / Map elements shown (default 100). */
    maxArrayLength?: number | null;
    /** Characters of a string shown (default 10000). */
    maxStringLength?: number | null;
    /** Line length at which entries are split over several lines (default 80). */
    breakLength?: number;
    /** false/number: how many inner levels are combined on one line (default 3); true: as few lines as possible. */
    compact?: boolean | number;
    sorted?: boolean | ((a: string, b: string) => number);
    /** Show getter values (default false: `[Getter]`). */
    getters?: boolean;
}

interface InspectFunction {
    (value: unknown, options?: InspectOptions): string;
    (value: unknown, showHidden?: boolean, depth?: number | null, colors?: boolean): string;
    /** Symbol.for('nodejs.util.inspect.custom'). */
    readonly custom: symbol;
    defaultOptions: InspectOptions;
    /** The style (a key of `colors`) of each kind of value: special, number, bigint, boolean, undefined, null, string, symbol, date, regexp, module. Mutable. */
    styles: Record<string, string>;
    /** The ANSI [open, close] codes of each style name, as used by styleText. Mutable. */
    colors: Record<string, [number, number]>;
}

interface PromisifyFunction {
    <T = any>(original: (...args: any[]) => void): (...args: any[]) => Promise<T>;
    /** Symbol.for('nodejs.util.promisify.custom'). */
    readonly custom: symbol;
}

/** Style names accepted by util.styleText (colours map onto the terminal's 16 colours; modifiers have no effect). */
type StyleName =
    | "reset" | "bold" | "dim" | "italic" | "underline" | "blink" | "inverse" | "hidden" | "strikethrough"
    | "black" | "red" | "green" | "yellow" | "blue" | "magenta" | "cyan" | "white" | "gray" | "grey"
    | "blackBright" | "redBright" | "greenBright" | "yellowBright" | "blueBright" | "magentaBright" | "cyanBright"
    | "whiteBright"
    | "bgBlack" | "bgRed" | "bgGreen" | "bgYellow" | "bgBlue" | "bgMagenta" | "bgCyan" | "bgWhite" | "bgGray"
    | "bgGrey" | "bgBlackBright" | "bgRedBright" | "bgGreenBright" | "bgYellowBright" | "bgBlueBright"
    | "bgMagentaBright" | "bgCyanBright" | "bgWhiteBright";

interface UtilModule {
    /** printf-like formatting: `%s %d %i %f %j %o %O %c %%`; extra arguments are appended (inspected unless strings). */
    format(format?: unknown, ...args: unknown[]): string;
    formatWithOptions(inspectOptions: InspectOptions, format?: unknown, ...args: unknown[]): string;
    /** A string representation of any value, for debugging (circular references, depth limit, line breaking). */
    inspect: InspectFunction;
    /** Make `constructor.prototype` inherit from `superConstructor.prototype` (legacy). */
    inherits(constructor: Function, superConstructor: Function): void;
    /** Turn a function taking an error-first callback as its last argument into one returning a Promise. */
    promisify: PromisifyFunction;
    /** Remove ANSI escape sequences. */
    stripVTControlCharacters(str: string): string;
    /** Wrap `text` in the ANSI codes of one or more styles, e.g. `styleText("red", "error")`. */
    styleText(format: StyleName | StyleName[], text: string): string;
    /** Deep strict equality of two values. */
    isDeepStrictEqual(a: unknown, b: unknown): boolean;

    /** Type checks by a value's built-in type (`isPromise`, `isDate`, `isUint8Array`, …). */
    readonly types: UtilTypes;
    /** The callback version of a function returning a promise: its last argument becomes `(err, value) => …`. */
    callbackify<T>(fn: (...args: any[]) => PromiseLike<T>): (...args: any[]) => void;
    /** Wrap `fn` so that its first call prints a DeprecationWarning; with `code`, once for every function sharing it. */
    deprecate<T extends Function>(fn: T, msg: string, code?: string): T;
    /** A logger writing `SECTION pid: message` to stderr while NODE_DEBUG names the section (`*` wildcards). */
    debuglog(section: string, callback?: (logger: DebugLogger) => void): DebugLogger;
    /** Alias of debuglog. */
    debug(section: string, callback?: (logger: DebugLogger) => void): DebugLogger;
    /** Parse the content of a `.env` file (`KEY=value`, `export`, comments, quotes). */
    parseEnv(content: string): Record<string, string>;
    /** A promise that resolves once `signal` aborts. */
    aborted(signal: AbortSignal, resource: object): Promise<void>;
    /** The name of a (negative) system error number: `-2` → `'ENOENT'`. */
    getSystemErrorName(err: number): string;
    /** The message of a (negative) system error number: `-2` → `'no such file or directory'`. */
    getSystemErrorMessage(err: number): string;
    /** Every known system error: errno → [name, message]. */
    getSystemErrorMap(): Map<number, [string, string]>;
    /** The string with lone surrogates replaced by U+FFFD. */
    toUSVString(string: string): string;
    /** The global TextEncoder / TextDecoder. */
    readonly TextEncoder: typeof TextEncoder;
    readonly TextDecoder: typeof TextDecoder;
    /** A MIME type (WHATWG): `type/subtype` and parameters. */
    readonly MIMEType: MIMETypeConstructor;
    readonly MIMEParams: MIMEParamsConstructor;
    /** Node's command line parser: GNU-style options, `--`, short groups, tokens. */
    parseArgs<const T extends ParseArgsConfig>(config?: T): ParsedResults<T>;
    /**
     * Define a program's command line (#79): the definition drives parsing (`command.parse(argv)` → typed `Args`),
     * validation, the generated `--help`, Tab completion in bash and the man page. Export it as `command`.
     */
    defineCommand<const D extends CommandDefinition>(definition: D): Command<D>;
}

interface DebugLogger {
    (...args: unknown[]): void;
    /** Whether NODE_DEBUG names this logger's section. */
    readonly enabled: boolean;
}

interface UtilTypes {
    isAnyArrayBuffer(value: unknown): value is ArrayBuffer;
    isArrayBuffer(value: unknown): value is ArrayBuffer;
    isArrayBufferView(value: unknown): value is ArrayBufferView;
    isArgumentsObject(value: unknown): boolean;
    /**
     * Always false for `async` functions compiled by the ROM's TypeScript pipeline: Babel lowers them to ordinary
     * functions (Rhino has no async functions).
     */
    isAsyncFunction(value: unknown): boolean;
    isBigInt64Array(value: unknown): boolean;
    isBigIntObject(value: unknown): boolean;
    isBigUint64Array(value: unknown): boolean;
    isBooleanObject(value: unknown): value is Boolean;
    isBoxedPrimitive(value: unknown): boolean;
    isCryptoKey(value: unknown): boolean;
    isDataView(value: unknown): value is DataView;
    isDate(value: unknown): value is Date;
    isExternal(value: unknown): boolean;
    isFloat32Array(value: unknown): value is Float32Array;
    isFloat64Array(value: unknown): value is Float64Array;
    isGeneratorFunction(value: unknown): boolean;
    isGeneratorObject(value: unknown): boolean;
    isInt8Array(value: unknown): value is Int8Array;
    isInt16Array(value: unknown): value is Int16Array;
    isInt32Array(value: unknown): value is Int32Array;
    isKeyObject(value: unknown): boolean;
    isMap(value: unknown): value is Map<unknown, unknown>;
    isMapIterator(value: unknown): boolean;
    isModuleNamespaceObject(value: unknown): boolean;
    /** An Error object (also a subclass instance: `instanceof Error`, as there are no realms). */
    isNativeError(value: unknown): value is Error;
    isNumberObject(value: unknown): value is Number;
    isPromise(value: unknown): value is Promise<unknown>;
    isProxy(value: unknown): boolean;
    isRegExp(value: unknown): value is RegExp;
    isSet(value: unknown): value is Set<unknown>;
    isSetIterator(value: unknown): boolean;
    isSharedArrayBuffer(value: unknown): boolean;
    isStringObject(value: unknown): value is String;
    isSymbolObject(value: unknown): value is Symbol;
    isTypedArray(value: unknown): value is ArrayBufferView;
    isUint8Array(value: unknown): value is Uint8Array;
    isUint8ClampedArray(value: unknown): value is Uint8ClampedArray;
    isUint16Array(value: unknown): value is Uint16Array;
    isUint32Array(value: unknown): value is Uint32Array;
    isWeakMap(value: unknown): value is WeakMap<object, unknown>;
    isWeakSet(value: unknown): value is WeakSet<object>;
}

interface MIMEParams extends Iterable<[string, string]> {
    delete(name: string): void;
    get(name: string): string | null;
    has(name: string): boolean;
    set(name: string, value: string): void;
    entries(): IterableIterator<[string, string]>;
    keys(): IterableIterator<string>;
    values(): IterableIterator<string>;
    toString(): string;
    toJSON(): string;
}

interface MIMEParamsConstructor {
    new (): MIMEParams;
}

interface MIMEType {
    type: string;
    subtype: string;
    /** `type/subtype`. */
    readonly essence: string;
    readonly params: MIMEParams;
    toString(): string;
    toJSON(): string;
}

interface MIMETypeConstructor {
    new (input: string | { toString(): string }): MIMEType;
}

// ── util.parseArgs ──────────────────────────────────────────────────────────────

interface ParseArgsOptionConfig {
    type: 'string' | 'boolean';
    /** A single-character alias (`-f`). */
    short?: string;
    /** Collect every occurrence into an array. */
    multiple?: boolean;
    default?: string | boolean | string[] | boolean[];
}

interface ParseArgsConfig {
    /** The arguments (default: `process.argv.slice(2)`). */
    args?: readonly string[];
    options?: Record<string, ParseArgsOptionConfig>;
    /** Throw on unknown options and wrong values (default true). */
    strict?: boolean;
    /** Accept positionals (default: `!strict`). */
    allowPositionals?: boolean;
    /** `--no-<flag>` sets a boolean option to false. */
    allowNegative?: boolean;
    /** Return the tokens too. */
    tokens?: boolean;
}

type ParseArgsToken =
    | { kind: 'option'; name: string; rawName: string; index: number; value: string | undefined; inlineValue: boolean | undefined }
    | { kind: 'positional'; index: number; value: string }
    | { kind: 'option-terminator'; index: number };

type ParseArgsOptionValue<O> = O extends { type: 'string' }
    ? (O extends { multiple: true } ? string[] : string)
    : (O extends { multiple: true } ? boolean[] : boolean);

type ParsedValues<T> = T extends { options: infer O extends Record<string, ParseArgsOptionConfig> }
    ? { -readonly [K in keyof O as O[K] extends { default: {} } ? K : never]: ParseArgsOptionValue<O[K]> }
        & { -readonly [K in keyof O as O[K] extends { default: {} } ? never : K]?: ParseArgsOptionValue<O[K]> }
    : Record<string, string | boolean | undefined>;

interface ParsedResults<T> {
    values: ParsedValues<T>;
    positionals: string[];
    tokens?: ParseArgsToken[];
}

// ── util.defineCommand (#79) ────────────────────────────────────────────────────

/** Built-in completions: files and directories, directories, programs on PATH, device ids and /dev names. */
type CompletionKind = 'file' | 'directory' | 'program' | 'device';

interface CompletionContext {
    /** The working directory of the shell. */
    cwd: string;
    /** The arguments before the word being completed (of this (sub)command level). */
    words: string[];
    /** Whether names starting with a dot are offered (bash.autocompleteHidden). */
    showHidden?: boolean;
}

type CommandCompleter = CompletionKind | ((partial: string, context: CompletionContext) => string[]);

type CommandValueType = 'string' | 'boolean' | 'number' | 'integer';

interface CommandOption {
    /** 'boolean' (a flag; the default unless `choices` is given), 'string', 'number' or 'integer'. */
    type?: CommandValueType;
    /** The values allowed (the option takes a string). */
    choices?: readonly string[];
    /** 'number' / 'integer': the smallest and largest value allowed. */
    min?: number;
    max?: number;
    /** A single-character alias (`-r`). */
    short?: string;
    /** May be given several times: the value is an array. */
    multiple?: boolean;
    /** The value when the option is not given. */
    default?: unknown;
    description?: string;
    /** The value's name in the help (`--depth <n>`). */
    placeholder?: string;
    /** Check a value: true, or a message saying what is wrong. */
    validate?: (value: any) => true | string;
    /** Tab completion of the value. */
    complete?: CommandCompleter;
}

interface CommandPositional {
    name: string;
    description?: string;
    /** Must be given. */
    required?: boolean;
    /** The last positional only: takes the rest (an array). */
    variadic?: boolean;
    /**
     * With `variadic`: once the positionals before it are given, the remaining words are its values as they are,
     * options included (the arguments of a program or script the command runs: `bash script.sh -v`).
     */
    passthrough?: boolean;
    type?: Exclude<CommandValueType, 'boolean'>;
    choices?: readonly string[];
    /** 'number' / 'integer': the smallest and largest value allowed. */
    min?: number;
    max?: number;
    placeholder?: string;
    validate?: (value: any) => true | string;
    /** Tab completion (default: files, for string positionals). */
    complete?: CommandCompleter;
}

interface CommandDefinition {
    /** The program's name in messages and the help (default: its file name). */
    name?: string;
    /** What the command does: the help's and man page's description. */
    description?: string;
    options?: Record<string, CommandOption>;
    positionals?: readonly CommandPositional[];
    /** Subcommands (`systemctl start`): the first positional names one, the rest is its command line. */
    subcommands?: Record<string, Command<any>>;
    /** Example command lines for the help and the man page. */
    examples?: readonly string[];
}

type CommandBaseValue<O> = O extends { choices: readonly (infer C)[] } ? C
    : O extends { type: 'number' | 'integer' } ? number
    : O extends { type: 'string' } ? string
    : boolean;

type CommandOptionValue<O> = O extends { multiple: true } ? CommandBaseValue<O>[]
    : O extends { default: {} } ? CommandBaseValue<O>
    : CommandBaseValue<O> extends boolean ? boolean
    : CommandBaseValue<O> | undefined;

type CommandValues<D> = D extends { options: infer O }
    ? { [K in keyof O]: CommandOptionValue<O[K]> } & { help: boolean }
    : { help: boolean };

type CommandPositionalValue<P> = P extends { variadic: true } ? CommandBaseValue<P & { type: P extends { type: infer T } ? T : 'string' }>[]
    : P extends { required: true } ? CommandBaseValue<P & { type: P extends { type: infer T } ? T : 'string' }>
    : CommandBaseValue<P & { type: P extends { type: infer T } ? T : 'string' }> | undefined;

type CommandPositionals<D> = D extends { positionals: infer P extends readonly CommandPositional[] }
    ? { [E in P[number] as E['name']]: CommandPositionalValue<E> }
    : {};

type CommandSubcommand<D> = D extends { subcommands: infer S }
    ? { [K in keyof S]: { name: K; args: S[K] extends Command<infer SD> ? Args<SD> : never } }[keyof S] | undefined
    : undefined;

/** A parsed command line. */
interface Args<D> {
    /** Whether the option was given on the command line. */
    has(name: keyof CommandValues<D> & string): boolean;
    /** The option's value: what was given, else its default (false for a flag, [] for `multiple`, else undefined). */
    get<K extends keyof CommandValues<D> & string>(name: K): CommandValues<D>[K];
    /** Every option's value. */
    readonly values: CommandValues<D>;
    /** The positionals by name. */
    readonly positionals: CommandPositionals<D>;
    /** The positionals as given, in order. */
    readonly rest: string[];
    /** The subcommand given and its arguments (undefined if there is none). */
    readonly subcommand: CommandSubcommand<D>;
}

/** What `tryParse` returns: the arguments, or the help asked for, or what is wrong. */
type CommandParseOutcome<D> =
    | { ok: true; args: Args<D> }
    | { ok: false; help: string; command: string }
    | { ok: false; error: Error & { code: 'ERR_USAGE'; command: string; usage: string }; command: string };

interface Command<D = CommandDefinition> {
    readonly definition: D;
    /** The program's name (the definition's, else the running program's). */
    readonly name: string;
    readonly description: string | undefined;
    /**
     * Parse a command line (default: the program's arguments). `--help` / `-h` prints the help and exits with code 0;
     * a wrong command line prints `prog: message` and the usage on stderr and exits with code 2.
     */
    parse(argv?: readonly string[]): Args<D>;
    /** Parse without printing or exiting (bash's builtins use it). `prefix` is the name in messages. */
    tryParse(argv?: readonly string[], prefix?: string): CommandParseOutcome<D>;
    /** Report a wrong command line found by the program (`prog: message`, the usage) and exit with code 2. */
    fail(message: string): never;
    /** `Usage: name [options] <args>`. */
    usage(prefix?: string): string;
    /** The generated help text. */
    help(prefix?: string, width?: number): string;
    /** Tab completion: the candidates for `partial` after `words` (the arguments before it). */
    complete(words: readonly string[], partial: string, context?: Partial<CompletionContext>): string[];
}

declare function require(id: "util"): UtilModule;
declare function require(id: "node:util"): UtilModule;
declare module "util" { const util: UtilModule; export = util; }
declare module "node:util" { const util: UtilModule; export = util; }
