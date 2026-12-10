// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/redstone.ts — `redstone`: the computer's redstone inputs and outputs on its six sides (plain, analogue and
// bundled), around the native `internal/redstone` (#62). Also available as `rs`; changes queue the `redstone` event
// (`system.on('redstone', …)`).

import native from 'internal/redstone';

export const getAnalogInput = native.getAnalogInput;
export const getAnalogOutput = native.getAnalogOutput;
export const getAnalogueInput = native.getAnalogueInput;
export const getAnalogueOutput = native.getAnalogueOutput;
export const getBundledInput = native.getBundledInput;
export const getBundledOutput = native.getBundledOutput;
export const getInput = native.getInput;
export const getOutput = native.getOutput;
export const getSides = native.getSides;
export const setAllBundledOutput = native.setAllBundledOutput;
export const setAnalogOutput = native.setAnalogOutput;
export const setAnalogueOutput = native.setAnalogueOutput;
export const setBundledOutput = native.setBundledOutput;
export const setOutput = native.setOutput;

// The exports implement the module's public type (types/redstone.d.ts).
type Exports<T extends RedstoneModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/redstone')>;
