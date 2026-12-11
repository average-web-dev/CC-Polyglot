// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// chat host <name> [nick] | chat join <name> <nick> — a chat room between computers, over `rednet`.
//
// The host computer keeps the room and relays what is said (and takes part itself); `join` finds the host by the room's
// name (rednet.lookup('chat', name)). A split screen: the conversation above, the line being typed below. Commands:
// /me <action>, /nick <name>, /users, /help, /quit (also Ctrl+C / Ctrl+D). Clients are dropped after 30 seconds without a
// sign of life (they ping every 10). Exit codes: 0 left, 1 failed (no such room, nick taken), 2 wrong usage.

import rednetSync from 'rednet';
import rednet from 'rednet/promises';
import { Term } from '/rom/lib/term';
import { CSI, Key } from '/rom/lib/tty';
import { computerId } from '/rom/lib/internal/net';
import { hostname } from '/rom/lib/internal/hostname';
import { NICK_RE, PROTOCOL, Room } from '/rom/lib/internal/chat';
import type { HostMessage, Outgoing } from '/rom/lib/internal/chat';
import { defineCommand } from 'util';
import { fail, isSuspendKey, suspend } from '/rom/lib/internal/program';
import { ExitCode } from '/rom/lib/internal/constants';

export const command = defineCommand({
    name: 'chat',
    description: 'A chat room between computers, over rednet: the conversation above, the line being typed below. '
        + 'In the room: /me <action>, /nick <name>, /users, /help, /quit (also Ctrl+C / Ctrl+D).',
    subcommands: {
        host: defineCommand({
            description: 'Open a room on this computer (it relays what is said and takes part itself)',
            positionals: [{ name: 'name', required: true, complete: () => [] },
                { name: 'nick', description: 'Default: the hostname', complete: () => [] }],
        }),
        join: defineCommand({
            description: 'Join the room of that name (found with rednet.lookup)',
            positionals: [{ name: 'name', required: true, complete: () => [] }, { name: 'nick', required: true, complete: () => [] }],
        }),
    },
    examples: ['chat host lobby', 'chat join lobby ann'],
});
const HELP = ['/me <action>   describe what you do', '/nick <name>   change your nick', '/users         who is here',
    '/help          this text', '/quit          leave (Ctrl+C works too)'];
const PING_SECONDS = 10;
const DEAD_SECONDS = 30;

/** The screen: the lines of the conversation above, the typed line below. */
class Screen {
    readonly lines: string[] = [];
    input = '';
    readonly #term = new Term();

    constructor() {
        process.stdout.write(CSI.alternateScreen(true) + CSI.bracketedPaste(true));
        process.stdin.setRawMode(true);
        this.#term.setCursorBlink(true);
    }

    add(text: string): void {
        this.lines.push(...text.split('\n'));
        if (this.lines.length > 500) this.lines.splice(0, this.lines.length - 500);
        this.draw();
    }

    draw(): void {
        let { width, height } = this.#term.getSize();
        let rows = height - 2;
        let wrapped: string[] = [];
        for (let line of this.lines) {
            if (line === '') wrapped.push('');
            for (let i = 0; i < line.length; i += width) wrapped.push(line.slice(i, i + width));
        }
        let shown = wrapped.slice(-rows);
        for (let y = 0; y < rows; y++) {
            this.#term.setCursorPos({ x: 0, y });
            this.#term.clearLine();
            this.#term.write(shown[y - (rows - shown.length)] ?? '');
        }
        this.#term.setCursorPos({ x: 0, y: rows });
        this.#term.clearLine();
        this.#term.write('─'.repeat(width));
        let prompt = '> ' + this.input;
        let visible = prompt.length >= width ? prompt.slice(prompt.length - width + 1) : prompt;
        this.#term.setCursorPos({ x: 0, y: rows + 1 });
        this.#term.clearLine();
        this.#term.write(visible);
    }
}

export async function main(argv: string[]): Promise<void> {
    let sub = command.parse(argv).subcommand;
    if (sub === undefined) return command.fail('missing command (host or join)');
    let mode = sub.name;
    let { name, nick: nickArg } = sub.args.positionals as { name: string; nick?: string };
    let nick = nickArg ?? hostname().slice(0, 16);
    if (!NICK_RE.test(nick)) return fail('chat', `${nick}: invalid nick (letters, digits, . _ -, at most 16)`, ExitCode.USAGE);
    if (!process.stdout.isTTY) return fail('chat', 'needs a terminal');

    let own = computerId();
    let hostId: number;
    let room: Room | undefined;
    if (mode === 'host') {
        hostId = own;
        room = new Room(name);
        rednetSync.host(PROTOCOL, name);
    } else {
        let found = await rednet.lookup(PROTOCOL, name);
        if (found === undefined) return fail('chat', `${name}: no such room`);
        hostId = found;
    }

    let screen = new Screen();
    let now = () => Date.now() / 1000;
    let lastHeard = now();
    let joined = false;
    let failure: string | undefined;
    process.on('exit', () => {
        if (failure === undefined) return;
        process.stdout.write(CSI.alternateScreen(false));
        console.error(`chat: ${failure}`);
    });

    /** Send what the room produced: lines for this computer are shown, the rest goes out. */
    const dispatch = (outgoing: Outgoing[]): void => {
        for (let { to, message } of outgoing) {
            if (to === own) show(message); else void rednet.send(to, message, PROTOCOL);
        }
    };
    const show = (message: HostMessage): void => {
        if (message.t === 'line') {
            joined = true;
            screen.add(message.text);
        } else if (message.t === 'error') {
            // Before the room took us in (a taken nick), there is nothing to stay for.
            if (!joined) {
                failure = message.text;
                process.exitCode = 1;
                process.exit();
            }
            screen.add(`! ${message.text}`);
        } else if (message.t === 'closed') {
            screen.add('* the room was closed');
            setTimeout(() => process.exit(), 1500);
        }
    };
    const toHost = (message: object): void => {
        if (room !== undefined) dispatch(room.handle(own, message, now()));
        else void rednet.send(hostId, message, PROTOCOL);
    };
    let quitting = false;
    const quit = (): void => {
        if (quitting) return;
        quitting = true;
        // The farewell must be out before the program ends.
        let farewell = room !== undefined ? room.close(own) : [{ to: hostId, message: { t: 'leave' } }];
        let sent = farewell.map(({ to, message }) => rednet.send(to, message, PROTOCOL));
        void Promise.all(sent.map((p) => p.catch(() => false))).then(() => process.exit());
    };

    rednetSync.on('message', (incoming) => {
        if (incoming.protocol !== PROTOCOL || typeof incoming.message !== 'object' || incoming.message === null) return;
        if (room !== undefined) {
            dispatch(room.handle(incoming.sender, incoming.message, now()));
        } else if (incoming.sender === hostId) {
            lastHeard = now();
            show(incoming.message as HostMessage);
        }
    });

    if (room !== undefined) {
        toHost({ t: 'join', nick });
        screen.add(`* hosting ${name} as ${nick} — computers join with: chat join ${name} <nick>`);
        setInterval(() => dispatch(room.expire(now(), own)), PING_SECONDS * 1000);
    } else {
        toHost({ t: 'join', nick });
        setInterval(() => {
            toHost({ t: 'ping' });
            if (now() - lastHeard > DEAD_SECONDS) {
                screen.add('* connection lost');
                lastHeard = now();
            }
        }, PING_SECONDS * 1000);
    }

    const submit = (line: string): void => {
        if (line === '') return;
        if (!line.startsWith('/')) return toHost({ t: 'say', text: line });
        let [command, ...rest] = line.slice(1).split(' ');
        let text = rest.join(' ').trim();
        switch (command) {
            case 'me': return text === '' ? screen.add('! /me needs an action') : toHost({ t: 'me', text });
            case 'nick':
                if (!NICK_RE.test(text)) return screen.add('! invalid nick (letters, digits, . _ -, at most 16)');
                return toHost({ t: 'nick', nick: text });
            case 'users': return toHost({ t: 'users' });
            case 'help': return screen.add(HELP.join('\n'));
            case 'quit': return quit();
            default: return screen.add(`! unknown command /${command} (/help)`);
        }
    };

    process.stdin.on('keydown', (key) => {
        if (isSuspendKey(key)) return suspend();
        if (key.ctrlKey) {
            if (key.code === Key.KEY_C || key.code === Key.KEY_D) quit();
            return;
        }
        if (key.code === Key.ENTER) {
            let line = screen.input.trim();
            screen.input = '';
            submit(line);
        } else if (key.code === Key.BACKSPACE) {
            screen.input = screen.input.slice(0, -1);
        } else if (key.key.length === 1 && !key.altKey && !key.metaKey) {
            screen.input += key.key;
        }
        screen.draw();
    });
    process.stdin.on('paste', (paste) => {
        screen.input += String(paste.text ?? paste).replace(/\s+/g, ' ');
        screen.draw();
    });
    process.stdout.on('resize', () => screen.draw());
    // Continued after Ctrl+Z (fg): the alternate screen is blank again.
    process.on('SIGCONT', () => screen.draw());
    screen.draw();
}
