// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A DFPWM file on two real speakers: `Audio` streams it in the background (the speakers report room with
// `speaker_audio_empty`), pause stops the sound, and `speaker play` is ended with Ctrl+C. Audio_Test (Kotlin) checks
// afterwards that the speakers are silent.
import audio from 'audio';
import dfpwm from 'audio/dfpwm';
import fs from 'fs';
import system from 'system';
import systemPromises from 'system/promises';
import { spawn } from 'child_process';

const SAMPLES = 65536 * 3;
let pcm = new Int8Array(SAMPLES);
for (let i = 0; i < SAMPLES; i++) pcm[i] = Math.round(Math.sin(i * 2 * Math.PI / 96) * 80);
fs.writeFileSync('/music.dfpwm', dfpwm.encode(pcm));

test.eq(2, audio.speakers().length, 'two speakers');

let room = 0;
system.on('speaker_audio_empty', () => room++);
// The speakers play in real time while test ticks may run faster: wait by the clock, not by ticks.
let sleepUntil = async (done: () => boolean, ms: number): Promise<boolean> => {
    let deadline = Date.now() + ms;
    while (!done() && Date.now() < deadline) await systemPromises.sleep(1);
    return done();
};

let music = new Audio('/music.dfpwm');
await music.play();
test.eq(false, music.paused, 'playing');
test.assert(await sleepUntil(() => room >= 4, 15000), 'both speakers took more chunks as the first ones played (' + room + ')');
test.assert(music.currentTime > 0 && music.currentTime < music.duration, 'currentTime ' + music.currentTime);
music.pause();
test.eq(true, music.paused);

// A program ended by Ctrl+C (SIGINT) silences the speakers.
let child = spawn('/rom/lang/js/os/bin/speaker', ['play', '/music.dfpwm'], { stdio: 'pipe' });
let before = room;
test.assert(await sleepUntil(() => room > before, 15000), 'the speaker program plays');
let exit = await new Promise<{ code: number | null; signal: string | null }>((resolve) => {
    child.on('exit', (code: number | null, signal: string | null) => resolve({ code, signal }));
    child.kill('SIGINT');
});
test.eq('SIGINT', exit.signal, 'ended by SIGINT');

export {};
