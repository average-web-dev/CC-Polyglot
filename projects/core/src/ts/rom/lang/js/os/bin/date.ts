// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// date — the real date and time, or with -g the one of the world.

import fs from 'fs';
import system from 'system';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fail, fileError } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'date',
    description: 'Print the real date and time (-g: the day and time in the world), in the format given after a +.',
    options: {
        game: { short: 'g', description: 'The time in the world: %j is its day number' },
        utc: { short: 'u', description: 'In UTC' },
        date: { type: 'string', short: 'd', placeholder: 'string', description: 'This time instead of now: an ISO date, or @seconds' },
        reference: { type: 'string', short: 'r', placeholder: 'file', description: 'The time the file was modified', complete: 'file' },
        'iso-8601': { short: 'I', description: 'As %Y-%m-%d' },
        'rfc-email': { short: 'R', description: 'As in e-mail: Mon, 07 Dec 2026 14:03:00 +0100' },
    },
    positionals: [{ name: 'format', placeholder: '+format' }],
    examples: ['date', 'date +%H:%M', 'date -u "+%Y-%m-%d %H:%M:%S"', 'date -g'],
});

const DAYS = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October',
    'November', 'December'];

function pad(n: number, width = 2, fill = '0'): string {
    return String(n).padStart(width, fill);
}

/** `time` in ms; `day` replaces the day of the year (the world's day number). */
function format(time: number, pattern: string, utc: boolean, day?: number): string {
    // In UTC the offset is 0; otherwise shift the time so that the UTC getters read the local time.
    let offset = utc ? 0 : -new Date(time).getTimezoneOffset();
    let date = new Date(time + offset * 60000);
    let year = date.getUTCFullYear();
    let month = date.getUTCMonth();
    let dayOfMonth = date.getUTCDate();
    let weekday = date.getUTCDay();
    let hour = date.getUTCHours();
    let zone = (offset < 0 ? '-' : '+') + pad(Math.floor(Math.abs(offset) / 60));
    let minutes = Math.abs(offset) % 60;
    let field = (code: string): string => {
        switch (code) {
            case 'Y': return String(year);
            case 'C': return pad(Math.floor(year / 100));
            case 'y': return pad(year % 100);
            case 'm': return pad(month + 1);
            case 'd': return pad(dayOfMonth);
            case 'e': return pad(dayOfMonth, 2, ' ');
            case 'j': return day !== undefined ? String(day)
                : pad(Math.floor((Date.UTC(year, month, dayOfMonth) - Date.UTC(year, 0, 1)) / 86400000) + 1, 3);
            case 'H': return pad(hour);
            case 'k': return pad(hour, 2, ' ');
            case 'I': return pad(hour % 12 || 12);
            case 'l': return pad(hour % 12 || 12, 2, ' ');
            case 'M': return pad(date.getUTCMinutes());
            case 'S': return pad(date.getUTCSeconds());
            case 'N': return pad(date.getUTCMilliseconds(), 3) + '000000';
            case 'p': return hour < 12 ? 'AM' : 'PM';
            case 'a': return DAYS[weekday]!.slice(0, 3);
            case 'A': return DAYS[weekday]!;
            case 'u': return String(weekday || 7);
            case 'w': return String(weekday);
            case 'b': case 'h': return MONTHS[month]!.slice(0, 3);
            case 'B': return MONTHS[month]!;
            case 's': return String(Math.floor(time / 1000));
            case 'z': return zone + pad(minutes);
            case 'Z': return utc ? 'UTC' : zone + (minutes === 0 ? '' : pad(minutes));
            case 'F': return `${field('Y')}-${field('m')}-${field('d')}`;
            case 'T': return `${field('H')}:${field('M')}:${field('S')}`;
            case 'R': return `${field('H')}:${field('M')}`;
            case 'D': return `${field('m')}/${field('d')}/${field('y')}`;
            case 'n': return '\n';
            case 't': return '\t';
            case '%': return '%';
            default: return '%' + code;
        }
    };
    // Between % and the letter: - no padding, _ padding with spaces, 0 with zeros.
    return pattern.replace(/%([-_0]?)(.)/g, (_, flag: string, code: string) => {
        let text = field(code);
        if (flag === '' || !/^ *\d+$/.test(text)) return text;
        let digits = text.replace(/^[ 0]+(?=\d)/, '');
        return flag === '-' ? digits : digits.padStart(text.length, flag === '_' ? ' ' : '0');
    });
}

/** The time `text` names, in ms (NaN: none): @seconds, or an ISO date, which without a zone is local time. */
function parseDate(text: string, utc: boolean): number {
    if (/^@-?\d+(\.\d+)?$/.test(text)) return Number(text.slice(1)) * 1000;
    let match = /^(\d{4})-(\d\d)-(\d\d)(?:[ T](\d\d):(\d\d)(?::(\d\d))?)?$/.exec(text);
    if (match === null) return Date.parse(text);
    let [year, month, day, hour, minute, second] = match.slice(1).map((part) => Number(part ?? 0)) as number[];
    if (month! < 1 || month! > 12 || day! < 1 || day! > new Date(Date.UTC(year!, month!, 0)).getUTCDate()
        || hour! > 23 || minute! > 59 || second! > 59) return NaN;
    return utc ? Date.UTC(year!, month! - 1, day, hour, minute, second)
        : new Date(year!, month! - 1, day, hour, minute, second).getTime();
}

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let pattern = '%a %b %e %H:%M:%S %Z %Y';
    if (args.get('iso-8601')) pattern = '%F';
    if (args.get('rfc-email')) pattern = '%a, %d %b %Y %T %z';
    let given: string | undefined = args.positionals.format;
    if (given !== undefined) {
        if (!given.startsWith('+')) return fail('date', 'cannot set the date');
        pattern = given.slice(1);
    }

    let time = Date.now();
    let text = args.get('date');
    let file = args.get('reference');
    if (args.get('game')) {
        if (text !== undefined || file !== undefined) command.fail('-g takes neither -d nor -r');
        // The calendar is system.gameDate()'s (day 1 = 1970-01-01, in UTC); %j is the world's day number.
        if (given === undefined && !args.get('iso-8601') && !args.get('rfc-email')) pattern = 'Day %j %H:%M';
        let now = system.gameDate().getTime();
        console.log(format(now, pattern, true, Math.floor(now / 86400000) + 1));
        return;
    }
    if (text !== undefined) {
        time = parseDate(text, args.get('utc'));
        if (Number.isNaN(time)) return fail('date', `invalid date '${text}'`);
    } else if (file !== undefined) {
        try {
            time = fs.statSync(resolve(cwd, file)).mtimeMs;
        } catch (error: unknown) {
            return fileError('date', file, error);
        }
    }
    console.log(format(time, pattern, args.get('utc')));
}
