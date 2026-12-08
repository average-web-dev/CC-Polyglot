// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// bash's command language: lex + parse realistic command lines (pipelines, redirects, lists, quoting, expansions).
const syntax = require('/rom/lib/internal/shell/syntax');

const lines = [
    'ls -la /rom/bin | grep -v ".md" | sort | head -n 20 > /tmp/out.txt',
    'cd /home && ls -l *.ts "$HOME/docs" | grep -i "${PATTERN}" || true',
    'turtle tunnel 20 --torches && turtle go forward 3 || echo "failed: $?" >&2',
    'export PATH="/rom/bin:$PATH"; alias ll="ls -l"; ll /etc',
    'cat /var/log/gps-host.log 2>&1 | tail -n 50 | wc -l &',
    "echo 'single quoted $HOME' \"double $USER\" \\escaped && true",
];

exports.run = () => {
    let n = 0;
    for (let i = 0; i < 25; i++) {
        for (const line of lines) {
            n += syntax.lex(line).length;
            n += syntax.parse(line, { ll: 'ls -l' }).length;
        }
    }
    return n;
};
