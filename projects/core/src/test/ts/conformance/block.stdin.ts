// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

process.stdin.setEncoding('utf8');
process.stdin.on('data', (text: string) => process.stdout.write(text));

export {};
