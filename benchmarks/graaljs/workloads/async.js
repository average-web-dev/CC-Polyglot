// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// async/await-heavy code: chains of awaits on settled promises (microtask round trips), as /promises users write it.
async function leaf(i) {
    await null;
    return i;
}

async function chain(depth) {
    let n = 0;
    for (let i = 0; i < depth; i++) n += await leaf(i);
    return n;
}

exports.run = () => {
    const state = { done: false, value: 0 };
    Promise.all([chain(200), chain(200), chain(200)]).then(values => {
        state.value = values[0] + values[1] + values[2];
        state.done = true;
    });
    return state;
};
