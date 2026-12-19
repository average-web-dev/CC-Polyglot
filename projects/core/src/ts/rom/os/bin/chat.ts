// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// chat host <name> [nick] | chat join <name> <nick> — a chat room between computers, over `rednet`.
//
// The host computer keeps the room and relays what is said (and takes part itself); `join` finds the host by the room's
// name (rednet.lookup('chat', name)). The messages are CC: Tweaked's chat, so CraftOS's `chat` joins our rooms and ours
// joins CraftOS's. A split screen: the conversation above, the line being typed below. Commands: /me <action>,
// /nick <name>, /users (the host's), /help, /quit or /logout (also Ctrl+C / Ctrl+D). Both sides ping every 10 seconds
// and give up on the other after 30 without a sign of life. Exit codes: 0 left or sent away by the host, 1 failed (no
// such room, the host went silent), 2 wrong usage.

import rednetSync from 'rednet';
import rednet from 'rednet/promises';
import { Term } from '/rom/lib/term';
import { CSI, Key } from '/rom/lib/tty';
import { computerId } from '/rom/lib/internal/net';
import { hostname } from '/rom/lib/internal/hostname';
import { IDLE_LIMIT, MessageType, NICK_RE, PROTOCOL, Room, parseMessage } from '/rom/lib/internal/chat';
import type { ChatMessage, Outgoing } from '/rom/lib/internal/chat';
import { defineCommand } from 'util';
import { fail, isSuspendKey, suspend } from '/rom/lib/internal/program';
import { ExitCode } from '/rom/lib/internal/constants';

export const command = defineCommand({
    name: 'chat',
    description: 'A chat room between computers, over rednet (CC: Tweaked\'s chat, so CraftOS computers take part): '
        + 'the conversation above, the line being typed below. '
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
    '/help          this text', '/quit          leave (also /logout, Ctrl+C)'];
const PING_SECONDS = 10;
/** The largest user id CC's chat picks. */
const MAX_USER_ID = 2147483647;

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
    let userId = 1 + Math.floor(Math.random() * MAX_USER_ID);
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
    let leaving = false;
    let failure: string | undefined;
    process.on('exit', () => {
        if (failure === undefined) return;
        process.stdout.write(CSI.alternateScreen(false));
        console.error(`chat: ${failure}`);
    });

    /** Leave after a moment, so that the last lines can be read. */
    const leaveSoon = (code: number): void => {
        if (leaving) return;
        leaving = true;
        process.exitCode = code;
        setTimeout(() => process.exit(), 1500);
    };
    /** Send what the room produced: messages for this computer's user are shown, the rest goes out. */
    const dispatch = (outgoing: Outgoing[]): void => {
        for (let { to, message } of outgoing) {
            if (to === own && message.nUserID === userId) show(message);
            else void rednet.send(to, message, PROTOCOL);
        }
    };
    const toHost = (sType: string, fields: Partial<ChatMessage> = {}): void => {
        let message: ChatMessage = { sType, nUserID: userId, ...fields };
        if (room !== undefined) dispatch(room.handle(own, message, now()));
        else void rednet.send(hostId, message, PROTOCOL);
    };
    const show = (message: ChatMessage): void => {
        switch (message.sType) {
            case MessageType.TEXT:
                if (message.sText !== undefined) screen.add(message.sText);
                break;
            case MessageType.PING_TO_CLIENT:
                toHost(MessageType.PONG_TO_SERVER);
                break;
            case MessageType.KICK:
                screen.add('* disconnected by the host');
                leaveSoon(0);
                break;
        }
    };
    let quitting = false;
    const quit = (): void => {
        if (quitting) return;
        quitting = true;
        // The farewell must be out before the program ends.
        let farewell: Outgoing[] = room !== undefined ? room.close(userId)
            : [{ to: hostId, message: { sType: MessageType.LOGOUT, nUserID: userId } }];
        let sent = farewell.map(({ to, message }) => rednet.send(to, message, PROTOCOL));
        void Promise.all(sent.map((p) => p.catch(() => false))).then(() => process.exit());
    };

    rednetSync.on('message', (incoming) => {
        if (incoming.protocol !== PROTOCOL) return;
        if (room !== undefined) {
            dispatch(room.handle(incoming.sender, incoming.message, now()));
            return;
        }
        let message = parseMessage(incoming.message);
        if (incoming.sender !== hostId || message?.nUserID !== userId) return;
        lastHeard = now();
        show(message);
    });

    toHost(MessageType.LOGIN, { sUsername: nick });
    if (room !== undefined) {
        screen.add(`* hosting ${name} as ${nick} — computers join with: chat join ${name} <nick>`);
        setInterval(() => dispatch([...room.expire(now(), userId), ...room.ping(userId)]), PING_SECONDS * 1000);
    } else {
        setInterval(() => {
            toHost(MessageType.PING_TO_SERVER);
            if (now() - lastHeard > IDLE_LIMIT) {
                screen.add('* the host went silent');
                failure = `${name}: the host went silent`;
                leaveSoon(1);
            }
        }, PING_SECONDS * 1000);
    }

    const submit = (line: string): void => {
        if (line === '') return;
        let command = /^\/([a-z]+)/.exec(line)?.[1];
        if (command === 'quit' || command === 'logout') return quit();
        if (command === 'help') return screen.add(HELP.join('\n'));
        // Text and the other commands go to the host, which answers them as CC's does.
        toHost(MessageType.CHAT, { sText: line });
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
