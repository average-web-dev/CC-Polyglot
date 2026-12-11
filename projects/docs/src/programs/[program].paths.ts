// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

import { loadPrograms, programPage } from '../../.vitepress/programs.mts';

// A page per program and bash builtin, generated from the ROM's command definitions and man pages.
export default {
    watch: ['../../build/programs/programs.json'],
    paths() {
        return loadPrograms().map((program) => ({ params: { program: program.name }, content: programPage(program) }));
    },
};
