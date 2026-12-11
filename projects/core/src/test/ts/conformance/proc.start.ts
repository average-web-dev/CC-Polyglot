// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { args, reply } from './lib';

reply({ args: args(), cwd: process.cwd(), env: process.env.CONFORMANCE });
