// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Computer 28, on the other wired network (20.7): the rednet host "bravo" of the protocol "echo", which sends every
// message back with the protocol "echo-reply", through the repeater to the CraftOS computer.
import * as rednet from 'rednet';
import * as rednetPromises from 'rednet/promises';

rednet.host('echo', 'bravo');
rednet.on('message', (m) => {
    if (m.protocol === 'echo') void rednetPromises.send(m.sender, m.message, 'echo-reply');
});

export {};
