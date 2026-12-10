// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Runs next to a CC: Tweaked computer with the same id (see Coexistence_Test): this file must end up in CC: Polyglot's
// storage only.
import fs from 'fs';

fs.writeFileSync('/ran.txt', 'CC: Polyglot');

export {};
