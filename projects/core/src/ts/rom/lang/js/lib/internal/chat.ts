// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/chat.ts — the rules of `chat` (M5): a Room on the host computer keeps the users and turns what they
// send into what everybody sees. It is pure (no network, no screen): `handle` and `expire` return the messages to send.
//
// Clients send   { t: 'join', nick } | { t: 'say', text } | { t: 'me', text } | { t: 'nick', nick } | { t: 'users' }
//                | { t: 'leave' } | { t: 'ping' }
// The host sends { t: 'line', text } | { t: 'error', text } | { t: 'pong' } | { t: 'closed' }

export const PROTOCOL = 'chat';
export const NICK_RE = /^[A-Za-z0-9_.-]{1,16}$/;
/** Seconds without a sign of life after which the host drops a user. */
export const IDLE_LIMIT = 30;

const HOST_TYPES = ['line', 'error', 'pong', 'closed'];
const CLIENT_TYPES = ['join', 'say', 'me', 'nick', 'users', 'leave', 'ping'];

export type HostMessage =
    | { t: 'line'; text: string }
    | { t: 'error'; text: string }
    | { t: 'pong' }
    | { t: 'closed' };

export interface Outgoing {
    to: number;
    message: HostMessage;
}

interface User {
    nick: string;
    seen: number;
}

export class Room {
    readonly #users = new Map<number, User>();

    constructor(readonly name: string) {}

    /** The nicks, in the order they joined. */
    nicks(): string[] {
        return [...this.#users.values()].map((user) => user.nick);
    }

    has(id: number): boolean {
        return this.#users.has(id);
    }

    #taken(nick: string, except?: number): boolean {
        for (let [id, user] of this.#users) {
            if (id !== except && user.nick.toLowerCase() === nick.toLowerCase()) return true;
        }
        return false;
    }

    #say(text: string, except?: number): Outgoing[] {
        let out: Outgoing[] = [];
        for (let id of this.#users.keys()) {
            if (id !== except) out.push({ to: id, message: { t: 'line', text } });
        }
        return out;
    }

    /** What the host does with a message `from` a computer at time `now` (seconds). */
    handle(from: number, message: unknown, now: number): Outgoing[] {
        if (message === null || typeof message !== 'object') return [];
        let m = message as { t?: unknown; nick?: unknown; text?: unknown };
        // What a host sends is never answered (two hosts, or a host and its own echo, would answer each other for ever),
        // and neither is anything a non-member sends that is no client message.
        if (typeof m.t !== 'string' || HOST_TYPES.includes(m.t)) return [];
        let reply = (reply: HostMessage): Outgoing[] => [{ to: from, message: reply }];
        let user = this.#users.get(from);
        if (user !== undefined) user.seen = now;

        if (m.t === 'join') {
            if (typeof m.nick !== 'string' || !NICK_RE.test(m.nick)) return reply({ t: 'error', text: 'invalid nick' });
            if (this.#taken(m.nick, from)) return reply({ t: 'error', text: `the nick ${m.nick} is taken` });
            if (user === undefined) {
                this.#users.set(from, { nick: m.nick, seen: now });
                return [...this.#say(`* ${m.nick} joined`, from),
                    ...reply({ t: 'line', text: `* you joined ${this.name}: ${this.nicks().join(', ')}` })];
            }
            user.nick = m.nick;
            return reply({ t: 'pong' });
        }
        if (user === undefined) return CLIENT_TYPES.includes(m.t) ? reply({ t: 'error', text: 'not joined' }) : [];

        switch (m.t) {
            case 'ping':
                return reply({ t: 'pong' });
            case 'say':
                if (typeof m.text !== 'string' || m.text === '') return [];
                return this.#say(`<${user.nick}> ${m.text}`);
            case 'me':
                if (typeof m.text !== 'string' || m.text === '') return [];
                return this.#say(`* ${user.nick} ${m.text}`);
            case 'nick': {
                if (typeof m.nick !== 'string' || !NICK_RE.test(m.nick)) return reply({ t: 'error', text: 'invalid nick' });
                if (this.#taken(m.nick, from)) return reply({ t: 'error', text: `the nick ${m.nick} is taken` });
                let old = user.nick;
                user.nick = m.nick;
                return this.#say(`* ${old} is now ${m.nick}`);
            }
            case 'users':
                return reply({ t: 'line', text: `* users: ${this.nicks().join(', ')}` });
            case 'leave':
                return this.drop(from, 'left');
            default:
                return [];
        }
    }

    /** Remove a user (`left` or `timed out`) and tell the others. */
    drop(id: number, why: string): Outgoing[] {
        let user = this.#users.get(id);
        if (user === undefined) return [];
        this.#users.delete(id);
        return this.#say(`* ${user.nick} ${why}`);
    }

    /** Drop the users that were silent for IDLE_LIMIT seconds (the host itself, `except`, never). */
    expire(now: number, except?: number): Outgoing[] {
        let out: Outgoing[] = [];
        for (let [id, user] of [...this.#users]) {
            if (id !== except && now - user.seen > IDLE_LIMIT) out.push(...this.drop(id, 'timed out'));
        }
        return out;
    }

    /** Tell everybody that the room is closed. */
    close(except?: number): Outgoing[] {
        return [...this.#users.keys()].filter((id) => id !== except).map((id) => ({ to: id, message: { t: 'closed' } }));
    }
}
