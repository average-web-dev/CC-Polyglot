// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/bin/vim.ts — vim is vi (see /rom/lang/js/bin/vi.ts).

import { defineCommand } from 'util';
import { VI_DEFINITION } from '/rom/lang/js/bin/vi';

export { main } from '/rom/lang/js/bin/vi';
export const command = defineCommand({ ...VI_DEFINITION, name: 'vim' });
