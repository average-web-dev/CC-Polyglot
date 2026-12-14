// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Pocket action keys (#104 P7): the program takes action 1, the player presses 2 (nobody holds it) and then 1, and the
// program gets pocket_action for 1 only.
import pocket from 'pocket';
import system from 'system';

let pressed = new Promise<string>((resolve) => system.once('pocket_action', (action, label) => resolve(`${action} ${label}`)));
pocket.registerAction(1, 'Lights');
test.eq('1 Lights normal active', pocket.getActions()
    .map((a) => `${a.action} ${a.label} ${a.fallback ? 'fallback' : 'normal'} ${a.active ? 'active' : 'waiting'}`).join(', '));

test.eq('1 Lights', await pressed, 'the key press');
test.eq(true, pocket.unregisterAction(1), 'give the key up');
test.eq(0, pocket.getActions().length);

export {};
