// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { receive } from './lib';

const { pipe } = receive() as { pipe: { write(text: string): boolean; end(): void } };
pipe.write('through the handle\n');
pipe.end();
