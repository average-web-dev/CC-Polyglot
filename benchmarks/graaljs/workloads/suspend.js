// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Driver of the "await" suspend/resume measurement: an async function awaits n promises that the host resolves one
// by one from later host calls (as a /promises operation is settled by a later event).
let pending = null;

function hostOp() {
    return new Promise(resolve => { pending = resolve; });
}

exports.start = async n => {
    exports.result = undefined;
    let sum = 0;
    for (let i = 0; i < n; i++) sum += await hostOp();
    exports.result = sum;
};

exports.resume = value => {
    const resolve = pending;
    pending = null;
    resolve(value);
};
