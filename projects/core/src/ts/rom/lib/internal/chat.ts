// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/chat.ts — the rules of `chat` (M5): a Room on the host computer keeps the users and turns what they
// send into what everybody sees. It is pure (no network, no screen): `handle`, `ping` and `expire` return the messages
// to send.
//
// The messages are CC: Tweaked's chat (rednet protocol "chat"), so CraftOS's `chat` joins our rooms and ours joins
// CraftOS's. Every message names the user's random id, nUserID:
// Clients send   { sType: 'login', nUserID, sUsername } | { sType: 'chat', nUserID, sText } (a command is a text
//                starting with '/') | { sType: 'logout', nUserID } | { sType: 'ping to server' | 'pong to server', nUserID }
// The host sends { sType: 'text', nUserID, sText } | { sType: 'ping to client' | 'pong to client', nUserID }
//                | { sType: 'kick', nUserID }

export const PROTOCOL = 'chat';
export const NICK_RE = /^[A-Za-z0-9_.-]{1,16}$/;
/** Seconds without a sign of life after which the host drops a user, or a client gives up on its host. */
export const IDLE_LIMIT = 30;

export const MessageType = Object.freeze({
    LOGIN: 'login',
    CHAT: 'chat',
    LOGOUT: 'logout',
    PING_TO_SERVER: 'ping to server',
    PONG_TO_SERVER: 'pong to server',
    TEXT: 'text',
    PING_TO_CLIENT: 'ping to client',
    PONG_TO_CLIENT: 'pong to client',
    KICK: 'kick',
});

export interface ChatMessage {
    sType: string;
    nUserID: number;
    sText?: string;
    sUsername?: string;
}

export interface Outgoing {
    /** The computer the message goes to. */
    to: number;
    message: ChatMessage;
}

interface User {
    computer: number;
    nick: string;
    seen: number;
}

const COMMANDS = ['me', 'nick', 'users', 'help'];

/** The fields of a chat message, or undefined for anything else (a Map from Lua, a plain object from JS). */
export function parseMessage(value: unknown): ChatMessage | undefined {
    let get: (key: string) => unknown;
    if (value instanceof Map) get = (key) => value.get(key);
    else if (value !== null && typeof value === 'object') get = (key) => (value as Record<string, unknown>)[key];
    else return undefined;
    let sType = get('sType');
    let nUserID = get('nUserID');
    if (typeof sType !== 'string' || typeof nUserID !== 'number') return undefined;
    let message: ChatMessage = { sType, nUserID };
    let sText = get('sText');
    let sUsername = get('sUsername');
    if (typeof sText === 'string') message.sText = sText;
    if (typeof sUsername === 'string') message.sUsername = sUsername;
    return message;
}

export class Room {
    readonly #users = new Map<number, User>();

    constructor(readonly name: string) {}

    /** The nicks, in the order they joined. */
    nicks(): string[] {
        return [...this.#users.values()].map((user) => user.nick);
    }

    has(userId: number): boolean {
        return this.#users.has(userId);
    }

    #taken(nick: string, except?: number): boolean {
        for (let [id, user] of this.#users) {
            if (id !== except && user.nick.toLowerCase() === nick.toLowerCase()) return true;
        }
        return false;
    }

    #to(userId: number, sType: string, sText?: string): Outgoing[] {
        let user = this.#users.get(userId);
        if (user === undefined) return [];
        let message: ChatMessage = { sType, nUserID: userId };
        if (sText !== undefined) message.sText = sText;
        return [{ to: user.computer, message }];
    }

    #say(text: string): Outgoing[] {
        return [...this.#users.keys()].flatMap((id) => this.#to(id, MessageType.TEXT, text));
    }

    /** What the host does with a message `from` a computer at time `now` (seconds). */
    handle(from: number, value: unknown, now: number): Outgoing[] {
        let message = parseMessage(value);
        if (message === undefined) return [];
        let userId = message.nUserID;

        if (message.sType === MessageType.LOGIN) {
            let nick = message.sUsername?.trim();
            if (nick === undefined || nick === '') return [];
            if (this.#users.get(userId)?.computer === from) return [];
            let reply = (text: string): Outgoing[] => [
                { to: from, message: { sType: MessageType.TEXT, nUserID: userId, sText: text } },
                { to: from, message: { sType: MessageType.KICK, nUserID: userId } },
            ];
            if (this.#users.has(userId)) return reply('* That user id is in use, join again');
            if (this.#taken(nick)) return reply(`* The nick ${nick} is taken`);
            this.#users.set(userId, { computer: from, nick, seen: now });
            return [...this.#say(`* ${nick} has joined the chat`),
                ...this.#to(userId, MessageType.TEXT, `* Connected Users: ${this.nicks().join(' ')}`),
                ...this.#to(userId, MessageType.PING_TO_CLIENT)];
        }

        // Everything else only from the computer that logged the user in (others could not speak for it).
        let user = this.#users.get(userId);
        if (user === undefined || user.computer !== from) return [];
        user.seen = now;
        switch (message.sType) {
            case MessageType.LOGOUT:
                return this.drop(userId, 'has left the chat');
            case MessageType.PING_TO_SERVER:
                return this.#to(userId, MessageType.PONG_TO_CLIENT);
            case MessageType.CHAT:
                return message.sText === undefined ? [] : this.#chat(userId, user, message.sText);
            default:
                return [];
        }
    }

    #chat(userId: number, user: User, text: string): Outgoing[] {
        let command = /^\/([a-z]+)/.exec(text)?.[1];
        if (command === undefined) return this.#say(`<${user.nick}> ${text}`);
        let rest = text.slice(command.length + 2).trim();
        let tell = (line: string): Outgoing[] => this.#to(userId, MessageType.TEXT, line);
        switch (command) {
            case 'me':
                return rest === '' ? tell('* Usage: /me [words]') : this.#say(`* ${user.nick} ${rest}`);
            case 'nick': {
                if (rest === '') return tell('* Usage: /nick [nickname]');
                if (this.#taken(rest, userId)) return tell(`* The nick ${rest} is taken`);
                let old = user.nick;
                user.nick = rest;
                return this.#say(`* ${old} is now known as ${rest}`);
            }
            case 'users':
                return [...tell('* Connected Users:'), ...tell(`* ${this.nicks().join(' ')}`)];
            case 'help':
                return [...tell('* Available commands:'), ...tell(`* ${COMMANDS.map((c) => '/' + c).join(' ')} /logout`)];
            default:
                return tell(`* Unrecognised command: /${command}`);
        }
    }

    /** Remove a user (`has left the chat`, `has timed out`) and tell everybody. */
    drop(userId: number, why: string): Outgoing[] {
        let user = this.#users.get(userId);
        if (user === undefined) return [];
        this.#users.delete(userId);
        return this.#say(`* ${user.nick} ${why}`);
    }

    /** Ask every user for a sign of life (the host's own user, `except`, never). */
    ping(except?: number): Outgoing[] {
        return [...this.#users.keys()].filter((id) => id !== except).flatMap((id) => this.#to(id, MessageType.PING_TO_CLIENT));
    }

    /** Drop the users that were silent for IDLE_LIMIT seconds (the host's own user, `except`, never). */
    expire(now: number, except?: number): Outgoing[] {
        let out: Outgoing[] = [];
        for (let [id, user] of [...this.#users]) {
            if (id !== except && now - user.seen > IDLE_LIMIT) out.push(...this.drop(id, 'has timed out'));
        }
        return out;
    }

    /** End the room: every user is kicked, as CC's host does when it stops. */
    close(except?: number): Outgoing[] {
        return [...this.#users.keys()].filter((id) => id !== except).flatMap((id) => this.#to(id, MessageType.KICK));
    }
}
