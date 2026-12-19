// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 28, on the other wired network (20.7): the rednet host "bravo" of the protocol "echo", which sends every
// message back with the protocol "echo-reply", through the repeater to the CraftOS computer. Then a client of CC's own
// `chat host ccroom` on the CraftOS computer, with our chat messages (internal/chat): login, the host's ping, a line,
// /users, logout; "chat-done" tells the CraftOS computer how it went.
import * as rednet from 'rednet';
import * as rednetPromises from 'rednet/promises';

interface ChatMessage { sType: string; nUserID: number; sText?: string; sUsername?: string }
const { MessageType, PROTOCOL, parseMessage } = require('/rom/lib/internal/chat') as {
    MessageType: Record<'LOGIN' | 'CHAT' | 'LOGOUT' | 'TEXT' | 'PING_TO_CLIENT' | 'PONG_TO_SERVER', string>;
    PROTOCOL: string;
    parseMessage(value: unknown): ChatMessage | undefined;
};

rednet.host('echo', 'bravo');
const echo = (m: rednet.Message): void => {
    if (m.protocol === 'echo') void rednetPromises.send(m.sender, m.message, 'echo-reply');
};
rednet.on('message', echo);

let host: number | undefined;
for (let attempt = 0; attempt < 120 && host === undefined; attempt++) host = await rednetPromises.lookup(PROTOCOL, 'ccroom', { timeout: 1 });
test.assert(host !== undefined, 'no chat host ccroom');
const room = host!;
const userId = 1234567;
const texts: string[] = [];
let pinged = false;
const send = (sType: string, fields: Partial<ChatMessage> = {}) => rednetPromises.send(room, { sType, nUserID: userId, ...fields }, PROTOCOL);
const onChat = (m: rednet.Message): void => {
    let message = parseMessage(m.message);
    if (m.protocol !== PROTOCOL || m.sender !== room || message?.nUserID !== userId) return;
    if (message.sType === MessageType.TEXT && message.sText !== undefined) texts.push(message.sText);
    if (message.sType === MessageType.PING_TO_CLIENT) {
        pinged = true;
        void send(MessageType.PONG_TO_SERVER);
    }
};
rednet.on('message', onChat);
/** Wait until a line arrived (10 seconds at most). */
async function waitForText(text: string): Promise<void> {
    for (let i = 0; i < 100 && !texts.includes(text); i++) await new Promise((resolve) => setTimeout(resolve, 100));
    test.assert(texts.includes(text), `no line "${text}" in ${JSON.stringify(texts)}`);
}

let result = 'ok';
try {
    await send(MessageType.LOGIN, { sUsername: 'jsuser' });
    await waitForText('* jsuser has joined the chat');
    for (let i = 0; i < 100 && !pinged; i++) await new Promise((resolve) => setTimeout(resolve, 100));
    test.assert(pinged, 'the host never pinged');
    await send(MessageType.CHAT, { sText: 'hello cc' });
    await waitForText('<jsuser> hello cc');
    await send(MessageType.CHAT, { sText: '/users' });
    await waitForText('* Connected Users:');
    await waitForText('* jsuser');
    await send(MessageType.LOGOUT);
} catch (e) {
    result = String(e);
    throw e;
} finally {
    await rednetPromises.send(room, result, 'chat-done');
    rednet.off('message', echo);
    rednet.off('message', onChat);
    rednet.unhost('echo');
}
