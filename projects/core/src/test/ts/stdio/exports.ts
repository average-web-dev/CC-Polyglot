// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// What plain-JS `require()` sees of every ROM module (#49): the ROM is written with ES module syntax and compiled by
// Babel, but a module's exports must look exactly as they did when it was a CommonJS `export =` object — the same
// keys, no `__esModule` flag, and `require('console') === console`, `require('process') === process`.
//
// The key sets were recorded from the ROM before the switch. Only the internal single-function modules changed on
// purpose: /rom/lib/resolve, /rom/lib/internal/callable and /rom/lib/internal/emitter now export their function
// or class by name.

import * as prelude from './prelude';

const eq = prelude.eq;

// The programs need `env` (bash) from /rom/lib, which the test bios does not put on require.paths.
if (require.paths.indexOf('/rom/lib') < 0) require.paths.push('/rom/lib');

// Every ROM program exports its command line (util.defineCommand) and main.
const main = ['command', 'main'];
const expected: Record<string, [string, string[]]> = {
    'util': ['object', ['MIMEParams', 'MIMEType', 'TextDecoder', 'TextEncoder', 'aborted', 'callbackify', 'debug',
        'debuglog', 'defineCommand', 'deprecate', 'format', 'formatWithOptions', 'getSystemErrorMap',
        'getSystemErrorMessage', 'getSystemErrorName', 'inherits', 'inspect', 'isDeepStrictEqual', 'parseArgs',
        'parseEnv', 'promisify', 'stripVTControlCharacters', 'styleText', 'toUSVString', 'types']],
    'console': ['object', ['assert', 'clear', 'count', 'countReset', 'debug', 'dir', 'dirxml', 'error', 'group',
        'groupCollapsed', 'groupEnd', 'info', 'log', 'table', 'time', 'timeEnd', 'timeLog', 'trace', 'warn']],
    'process': ['object', ['addListener', 'argv', 'argv0', 'chdir', 'cwd', 'emitWarning', 'env', 'execArgv', 'exit',
        'exitCode', 'hrtime', 'kill', 'listenerCount', 'nextTick', 'off', 'on', 'once', 'pid', 'platform', 'ppid',
        'removeListener', 'stderr', 'stdin', 'stdout', 'uptime']],
    'readline': ['object', ['Interface', 'clearLine', 'clearScreenDown', 'createInterface', 'cursorTo',
        'moveCursor', 'promises']],
    'readline/promises': ['object', ['Interface', 'createInterface']],
    'timers': ['object', ['clearImmediate', 'clearInterval', 'clearTimeout', 'promises', 'setImmediate', 'setInterval',
        'setTimeout']],
    'timers/promises': ['object', ['scheduler', 'setImmediate', 'setInterval', 'setTimeout']],
    '/rom/lib/env': ['object', ['all', 'get', 'has', 'set', 'unset']],
    '/rom/lib/resolve': ['object', ['resolve']],
    '/rom/lib/internal/callable': ['object', ['callable']],
    '/rom/lib/internal/emitter': ['object', ['EventEmitter', 'errorMonitor']],
    '/rom/lib/internal/tty': ['object', ['CATCHABLE', 'CSI', 'Job', 'console', 'continueBackground', 'continueForeground',
        'createJob', 'createVirtual', 'current', 'cursorColumn', 'discardJob', 'endBoot', 'exists', 'exitCodeOf', 'foreground',
        'formatError', 'groupExists', 'handleSignals', 'inUse', 'kill', 'killGroup', 'killPid', 'processOf', 'processes', 'requestExit',
        'root', 'run', 'runChild', 'runForeground', 'setForeground', 'signalName', 'signalsChanged', 'start', 'terminal',
        'ttyOf', 'ttyStdio', 'wait', 'waitAll', 'waitFor', 'waitForeground', 'waitOnce', 'whenEnded']],
    '/rom/lib/internal/stream': ['object', ['CorkedWrites', 'FileWriteStream', 'LocalListeners', 'NullWriteStream', 'PipeReadStream',
        'PipeWriteStream', 'createPipe', 'discardOutput', 'emptyInput', 'fileInput', 'later', 'validateChunk']],
    '/rom/lib/internal/services': ['object', ['ETC_UNITS', 'LOG_DIR', 'LOG_LIMIT', 'ROM_UNITS', 'bootAsync',
        'brokenUnits', 'currentService', 'disable', 'enable', 'list', 'loadUnits', 'logPath', 'logs', 'normalize',
        'ready', 'register', 'reload', 'requestOp', 'restart', 'start', 'startManager', 'status', 'stop',
        'unregister']],
    'service': ['object', ['current', 'disable', 'enable', 'list', 'logs', 'off', 'on', 'ready', 'register', 'reload',
        'restart', 'start', 'status', 'stop', 'unregister']],
    'service/promises': ['object', ['current', 'disable', 'enable', 'list', 'logs', 'ready', 'register', 'reload',
        'restart', 'start', 'status', 'stop', 'unregister']],
    'storage': ['object', ['DIR', 'StorageError', 'journal', 'lock', 'open']],
    'storage/promises': ['object', ['DIR', 'StorageError', 'journal', 'lock', 'open']],
    '/rom/lib/internal/keys': ['object', ['InputDecoder', 'InputType', 'Key', 'MouseAction', 'MouseButton',
        'SEQUENCE_TIMEOUT_MS', 'SEQUENCE_TIMEOUT_TICKS', 'decodeFirst', 'decodeInput', 'hasSgrMouse', 'incompleteAt',
        'isModifierKey', 'mouseReportAt', 'stripMouse', 'toLegacy']],
    '/rom/lib/internal/csi': ['object', ['CSI']],
    '/rom/lib/internal/constants': ['object', ['BASH', 'Dir', 'ExitCode', 'JAVA_INT_MAX', 'MS_PER_TICK', 'TIMEOUT_MAX',
        'signalExitCode']],
    'tty': ['object', ['CSI', 'InputType', 'Key', 'KeyboardFlag', 'MouseAction', 'MouseButton', 'ReadStream', 'TTY',
        'WriteStream', 'decodeInput', 'isatty']],
    'term': ['object', ['ColorIndex', 'InputType', 'Key', 'MouseAction', 'MouseButton', 'Term']],
    'child_process': ['object', ['ChildProcess', 'exec', 'execSync', 'run', 'spawn', 'spawnSync']],
    'config': ['object', ['Config', 'ConfigError', 'ETC', 'define', 'get', 'getConfig', 'list', 'names', 'off', 'on',
        'once', 'option', 'parse', 'rawGet', 'rawKeys', 'rawSet', 'rawUnset', 'set', 'unset']],
    'os': ['object', ['EOL', 'arch', 'constants', 'homedir', 'hostname', 'platform', 'release', 'tmpdir', 'type',
        'uptime', 'version']],
    'events': ['function', ['EventEmitter', 'defaultMaxListeners', 'errorMonitor', 'getEventListeners',
        'getMaxListeners', 'listenerCount', 'on', 'once', 'setMaxListeners']],
    'path': ['object', ['basename', 'delimiter', 'dirname', 'extname', 'format', 'isAbsolute', 'join', 'normalize',
        'parse', 'posix', 'relative', 'resolve', 'sep', 'toNamespacedPath']],
    'dgram': ['object', ['BROADCAST', 'Socket', 'createSocket']],
    'dns': ['object', ['lookup', 'promises', 'resolve']],
    'dns/promises': ['object', ['lookup']],
    'rednet': ['object', ['host', 'off', 'on', 'unhost']],
    'rednet/promises': ['object', ['broadcast', 'host', 'lookup', 'receive', 'send', 'unhost']],
    'gps': ['object', ['GPS_PORT']],
    'gps/promises': ['object', ['GPS_PORT', 'locate']],
    'geometry': ['object', ['Point', 'Vector']],
    'image': ['object', ['blitDigit', 'drawBox', 'drawFilledBox', 'drawImage', 'drawLine', 'drawPixel', 'loadNfp',
        'loadNft', 'parseNfp', 'parseNft']],
    'color': ['object', ['Color', 'Dye']],
    'snbt': ['object', ['SnbtSyntaxError', 'parse', 'stringify']],
    'canvas': ['object', ['CHAR_HEIGHT', 'CHAR_WIDTH', 'Canvas']],
    'system': ['object', ['Signal', 'cancelAlarm', 'cancelTimer', 'clock', 'computerID', 'computerLabel', 'day',
        'emit', 'epoch', 'gameDate', 'getComputerID', 'getComputerLabel', 'getEngine', 'getHost', 'listenerCount',
        'off', 'on', 'once', 'process', 'processes', 'reboot', 'setAlarm', 'setComputerLabel', 'setEngine', 'shutdown',
        'sleep', 'startTimer', 'time', 'yield']],
    'system/promises': ['object', ['cancelAlarm', 'cancelTimer', 'clock', 'computerID', 'computerLabel', 'day',
        'emit', 'epoch', 'getComputerID', 'getComputerLabel', 'getEngine', 'getHost', 'process', 'processes', 'reboot',
        'setAlarm', 'setComputerLabel', 'setEngine', 'shutdown', 'sleep', 'startTimer', 'time', 'yield']],
    'peripheral': ['object', ['call', 'find', 'get', 'getDeviceOn', 'getMethods', 'getNames', 'getType', 'getUuid',
        'hasType', 'isPresent', 'list', 'off', 'on', 'once', 'wrap']],
    '/rom/lib/internal/devices': ['object', ['infoOf', 'start']],
    'peripheral/promises': ['object', ['call', 'get', 'getDeviceOn', 'getMethods', 'getNames', 'getType', 'getUuid',
        'hasType', 'isPresent', 'list']],
    'audio': ['object', ['Audio', 'MediaError', 'playNote', 'playSound', 'speakers', 'stop']],
    'audio/promises': ['object', ['playNote', 'playSound', 'speakers', 'stop']],
    'audio/dfpwm': ['object', ['Decoder', 'Encoder', 'SAMPLE_RATE', 'decode', 'encode']],
    '/rom/lib/internal/globals': ['object', []],
    '/rom/bin/bash': ['object', ['command', 'completer', 'getCwd', 'getExitCode', 'main', 'run', 'setCwd', 'start']],
    '/rom/bin/edit': ['object', main],
    '/rom/bin/vi': ['object', ['VI_DEFINITION', 'command', 'main']],
    '/rom/bin/vim': ['object', main],
    '/rom/os/bin/about': ['object', main],
    '/rom/os/bin/cat': ['object', main],
    '/rom/os/bin/chvt': ['object', main],
    '/rom/os/bin/chat': ['object', main],
    '/rom/os/bin/clear': ['object', main],
    '/rom/os/bin/config': ['object', main],
    '/rom/os/bin/cp': ['object', main],
    '/rom/os/bin/drive': ['object', main],
    '/rom/os/bin/echo': ['object', main],
    '/rom/os/bin/curl': ['object', main],
    '/rom/os/bin/gps': ['object', main],
    '/rom/os/bin/hostname': ['object', main],
    '/rom/os/bin/grep': ['object', main],
    '/rom/os/bin/id': ['object', main],
    '/rom/os/bin/import': ['object', main],
    '/rom/os/bin/js': ['object', main],
    '/rom/os/bin/kill': ['object', main],
    '/rom/os/bin/label': ['object', main],
    '/rom/os/bin/ls': ['object', main],
    '/rom/os/bin/man': ['object', main],
    '/rom/os/bin/mkdir': ['object', main],
    '/rom/os/bin/monitor': ['object', main],
    '/rom/os/bin/motd': ['object', main],
    '/rom/os/bin/mount': ['object', main],
    '/rom/os/bin/mv': ['object', main],
    '/rom/os/bin/peripherals': ['object', main],
    '/rom/os/bin/ps': ['object', main],
    '/rom/os/bin/ping': ['object', main],
    '/rom/os/bin/programs': ['object', main],
    '/rom/os/bin/reboot': ['object', main],
    '/rom/os/bin/redstone': ['object', main],
    '/rom/os/bin/rm': ['object', main],
    '/rom/os/bin/shutdown': ['object', main],
    '/rom/os/bin/sleep': ['object', main],
    '/rom/os/bin/systemctl': ['object', main],
    '/rom/os/bin/time': ['object', main],
    '/rom/os/bin/wget': ['object', main],
    '/rom/os/sbin/gps-host': ['object', main],
    '/rom/os/sbin/rednet-repeat': ['object', main],
};

for (const [name, [type, keys]] of Object.entries(expected)) {
    let m = require(name) as Record<string, unknown>;
    eq(typeof m, type, name + ': type');
    eq(Object.keys(m).sort().join(), keys.join(), name + ': keys');
    eq(Object.prototype.hasOwnProperty.call(m, '__esModule'), false, name + ': no __esModule flag');
    for (const key of keys) {
        // Everything is set, except the values that are undefined by design.
        if (!(name === 'process' && key === 'exitCode')) eq(m[key] !== undefined, true, name + '.' + key + ' is set');
    }
}

// The ROM wrappers pass on every function of the native module behind them (#60, #61, #62); the pure pass-through
// wrappers have exactly its keys.
// [wrapper, native module, keys the wrapper adds (null: not a pure pass-through), native keys it leaves out]
const wrappers: [string, string, string[] | null, string[]][] = [
    ['system', 'internal/system', null, []], ['system/promises', 'internal/system/promises', null, []],
    ['peripheral', 'internal/peripheral', null, ['setDeviceFile', 'removeDeviceFile']],
    ['peripheral/promises', 'internal/peripheral/promises', null, ['setDeviceFile', 'removeDeviceFile']],
    // fs adds Node's blocking `fooSync` names for the native `foo` (whose `foo` is the callback form there).
    ['fs', 'internal/fs', ['accessSync', 'appendFileSync', 'copyFileSync', 'cpSync', 'existsSync', 'lstatSync', 'mkdirSync',
        'readdirSync', 'readFileSync', 'realpathSync', 'renameSync', 'rmSync', 'rmdirSync', 'statSync', 'unlinkSync',
        'writeFileSync'], []],
    // Node's fs/promises has `constants` but not the access modes at the top level.
    ['fs/promises', 'internal/fs/promises', [], ['F_OK', 'R_OK', 'W_OK', 'X_OK']],
    ['redstone', 'internal/redstone', [], []], ['redstone/promises', 'internal/redstone/promises', [], []],
    ['rs', 'internal/redstone', [], []], ['rs/promises', 'internal/redstone/promises', [], []],
    ['screen', 'internal/screen', [], []], ['screen/promises', 'internal/screen/promises', [], []],
    ['async', 'internal/async', [], []],
];
for (const [name, nativeName, extras, omitted] of wrappers) {
    let wrapper = require(name) as Record<string, unknown>;
    let native = requireInternal(nativeName) as Record<string, unknown>;
    eq(Object.prototype.hasOwnProperty.call(wrapper, '__esModule'), false, name + ': no __esModule flag');
    // Some native keys stay internal (e.g. /dev is filled by the OS, internal/devices).
    let passed = Object.keys(native).filter((key) => omitted.indexOf(key) < 0);
    for (const key of passed) {
        eq(typeof wrapper[key], typeof native[key], name + ' passes on ' + nativeName + '.' + key);
    }
    if (extras !== null) eq(Object.keys(wrapper).sort().join(), passed.concat(extras).sort().join(), name + ': keys');
}
eq(require('rs').getInput, require('redstone').getInput,
    'rs is redstone');

// Modules whose value is an object of their own, as in Node.
eq(require('console'), console);
eq(require('process'), process);
// Lazily loaded members.
eq((require('readline') as ReadlineModule).promises, require('readline/promises'));
eq((require('timers') as TimersModule).promises, require('timers/promises'));
