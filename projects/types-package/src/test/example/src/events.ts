// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Native events typed from EventMap, events of your own from CustomEventMap, devices by type and /dev path.
import system from 'system';
import peripheral from 'peripheral';

declare global {
    interface CustomEventMap {
        score: [player: string, points: number];
    }
}

system.on('redstone', (side, strength) => console.log(side.toUpperCase(), strength.toFixed(0)));
system.on('score', (player, points) => console.log(player.length + points));
system.emit('score', 'alex', 3);

for (let monitor of peripheral.find('monitor')) monitor.setTextScale(0.5);
peripheral.wrap('/dev/printer0')?.newPage();

// @ts-expect-error the points are a number
system.emit('score', 'alex', 'three');

export {};
