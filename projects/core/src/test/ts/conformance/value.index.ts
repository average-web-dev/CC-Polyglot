// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Indices count from 0 in JS (@Index natives): the first index is 0, 0 arrives in Java as 0, a map keyed by index has
// its first entry at 0.
import conformance from 'conformance';
import { fail, reply } from './lib';

if (conformance.firstIndex() !== 0) fail(`firstIndex is ${conformance.firstIndex()}`);
if (conformance.indexSeen(0) !== 0) fail(`index 0 arrived as ${conformance.indexSeen(0)}`);
const indexed = conformance.indexed();
if (!(indexed instanceof Map) || indexed.get(0) !== 'a') fail(`indexed() is ${String(indexed)}`);
reply('ok');
