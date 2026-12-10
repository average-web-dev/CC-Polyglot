// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/bin/vim.ts — vim is vi (see /rom/bin/vi.ts).

import { defineCommand } from 'util';
import { VI_DEFINITION } from '/rom/bin/vi';

export { main } from '/rom/bin/vi';
export const command = defineCommand({ ...VI_DEFINITION, name: 'vim' });
