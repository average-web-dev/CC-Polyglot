// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import conformance from 'conformance/promises';
import { reply } from './lib';

reply(await Promise.all([conformance.delay('a'), conformance.delay('b')]));
