// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { receive, reply } from './lib';

const { n } = receive() as { n: number };
reply({ n: n + 1 });
