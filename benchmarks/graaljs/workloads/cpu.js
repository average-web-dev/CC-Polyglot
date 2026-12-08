// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Synthetic, for reference: a numeric sieve and string building (no ROM code).
exports.run = () => {
    const size = 60000;
    const sieve = new Uint8Array(size);
    let count = 0;
    for (let i = 2; i < size; i++) {
        if (sieve[i]) continue;
        count++;
        for (let j = i * 2; j < size; j += i) sieve[j] = 1;
    }
    let s = '';
    for (let i = 0; i < 3000; i++) s += String.fromCharCode(65 + i % 26);
    return count + s.length;
};
