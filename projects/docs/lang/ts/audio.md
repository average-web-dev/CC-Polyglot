<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# audio

## Audio {#Audio}

```ts
const theme = new Audio('/home/music/theme.dfpwm', { speakers: 'left' });
await theme.play();
```

## Audio.src {#Audio.src}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.src = 'https://example.com/song.dfpwm';   // a path or a URL
await music.play();
```

## Audio.currentSrc {#Audio.currentSrc}

```ts
const music = new Audio('/home/music/theme.dfpwm');
console.log(music.currentSrc);   // the resolved path
```

## Audio.srcObject {#Audio.srcObject}

```ts
import fs from 'fs';

const music = new Audio();
music.srcObject = fs.readFileSync('/home/music/theme.dfpwm');   // bytes instead of a path
await music.play();
```

## Audio.speakers {#Audio.speakers}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.speakers = ['speaker_0', 'speaker_1'];   // from the next play()
await music.play();
```

## Audio.error {#Audio.error}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onerror = () => console.error(`cannot play: ${music.error?.message}`);
music.play().catch(() => {});
```

## Audio.readyState {#Audio.readyState}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.load();
music.onloadeddata = () => console.log(music.readyState === music.HAVE_ENOUGH_DATA);
```

## Audio.paused {#Audio.paused}

```ts
const music = new Audio('/home/music/theme.dfpwm');
process.stdin.on('data', () => (music.paused ? music.play() : music.pause()));   // Enter toggles
```

## Audio.ended {#Audio.ended}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onended = () => console.log(music.ended);   // true
```

## Audio.seeking {#Audio.seeking}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.currentTime = 30;
console.log(music.seeking);
```

## Audio.duration {#Audio.duration}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onloadedmetadata = () => console.log(`${music.duration.toFixed(1)} s long`);
music.load();
```

## Audio.currentTime {#Audio.currentTime}

```ts
const music = new Audio('/home/music/theme.dfpwm');
await music.play();
setInterval(() => console.log(`${Math.floor(music.currentTime)} s`), 1000);
```

## Audio.loop {#Audio.loop}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.loop = true;   // background music
await music.play();
```

## Audio.muted {#Audio.muted}

```ts
const music = new Audio('/home/music/theme.dfpwm');
await music.play();
process.stdin.on('data', () => (music.muted = !music.muted));
```

## Audio.volume {#Audio.volume}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.volume = 0.3;
await music.play();
```

## Audio.playbackRate {#Audio.playbackRate}

```ts
const music = new Audio('/home/music/theme.dfpwm');
console.log(music.playbackRate);   // always 1: speakers play at one speed
```

## Audio.defaultPlaybackRate {#Audio.defaultPlaybackRate}

```ts
const music = new Audio('/home/music/theme.dfpwm');
console.log(music.defaultPlaybackRate);   // 1
```

## Audio.play {#Audio.play}

```ts
const music = new Audio('/home/music/theme.dfpwm');
try {
    await music.play();
} catch (error) {
    console.error('no speaker or a bad file:', error);
}
```

## Audio.pause {#Audio.pause}

```ts
const music = new Audio('/home/music/theme.dfpwm');
await music.play();
setTimeout(() => music.pause(), 10_000);
```

## Audio.load {#Audio.load}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.src = '/home/music/next.dfpwm';
music.load();   // back to the start of the new file
```

## Audio.onplay {#Audio.onplay}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onplay = () => console.log('playing');
await music.play();
```

## Audio.onplaying {#Audio.onplaying}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onplaying = () => console.log('the speakers have the first audio');
await music.play();
```

## Audio.onpause {#Audio.onpause}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onpause = () => console.log(`paused at ${music.currentTime} s`);
```

## Audio.onended {#Audio.onended}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onended = () => process.exit(0);
await music.play();
```

## Audio.onerror {#Audio.onerror}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onerror = () => console.error(music.error?.code);
```

## Audio.ontimeupdate {#Audio.ontimeupdate}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.ontimeupdate = () => process.stdout.write(`\r${music.currentTime.toFixed(0)} / ${music.duration.toFixed(0)} s`);
await music.play();
```

## Audio.onvolumechange {#Audio.onvolumechange}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onvolumechange = () => console.log(`volume ${music.volume}`);
music.volume = 0.5;
```

## Audio.onloadstart {#Audio.onloadstart}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onloadstart = () => console.log('loading …');
music.load();
```

## Audio.ondurationchange {#Audio.ondurationchange}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.ondurationchange = () => console.log(music.duration);
music.load();
```

## Audio.onloadedmetadata {#Audio.onloadedmetadata}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onloadedmetadata = () => console.log(`${music.duration} s`);
music.load();
```

## Audio.onloadeddata {#Audio.onloadeddata}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onloadeddata = () => console.log('ready to play');
music.load();
```

## Audio.oncanplay {#Audio.oncanplay}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.oncanplay = () => music.play();
music.load();
```

## Audio.oncanplaythrough {#Audio.oncanplaythrough}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.oncanplaythrough = () => console.log('loaded completely');
music.load();
```

## Audio.onseeking {#Audio.onseeking}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onseeking = () => console.log('seeking');
music.currentTime = 60;
```

## Audio.onseeked {#Audio.onseeked}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onseeked = () => console.log(`now at ${music.currentTime} s`);
music.currentTime = 60;
```

## Audio.HAVE_NOTHING {#Audio.HAVE_NOTHING}

```ts
const music = new Audio('/home/music/theme.dfpwm');
if (music.readyState === music.HAVE_NOTHING) music.load();
```

## Audio.HAVE_METADATA {#Audio.HAVE_METADATA}

```ts
const music = new Audio('/home/music/theme.dfpwm');
console.log(music.readyState >= music.HAVE_METADATA ? music.duration : 'not loaded');
```

## Audio.HAVE_CURRENT_DATA {#Audio.HAVE_CURRENT_DATA}

```ts
const music = new Audio('/home/music/theme.dfpwm');
console.log(music.readyState >= music.HAVE_CURRENT_DATA);
```

## Audio.HAVE_FUTURE_DATA {#Audio.HAVE_FUTURE_DATA}

```ts
const music = new Audio('/home/music/theme.dfpwm');
console.log(music.readyState >= music.HAVE_FUTURE_DATA);
```

## Audio.HAVE_ENOUGH_DATA {#Audio.HAVE_ENOUGH_DATA}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.load();
music.onloadeddata = () => console.log(music.readyState === music.HAVE_ENOUGH_DATA);   // 4
```

## Audio.addEventListener {#Audio.addEventListener}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.addEventListener('ended', () => console.log('done'), { once: true });
await music.play();
```

## MediaError {#MediaError}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onerror = () => {
    if (music.error?.code === MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED) console.error('not a DFPWM or WAV file');
};
```

## MediaError.code {#MediaError.code}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onerror = () => console.error(`error ${music.error?.code}`);
```

## MediaError.message {#MediaError.message}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onerror = () => console.error(music.error?.message);
```

## MediaError.MEDIA_ERR_ABORTED {#MediaError.MEDIA_ERR_ABORTED}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onerror = () => {
    if (music.error?.code === MediaError.MEDIA_ERR_ABORTED) console.log('stopped before it loaded');
};
```

## MediaError.MEDIA_ERR_NETWORK {#MediaError.MEDIA_ERR_NETWORK}

```ts
const music = new Audio('https://example.com/song.dfpwm');
music.onerror = () => {
    if (music.error?.code === MediaError.MEDIA_ERR_NETWORK) console.error('download failed');
};
```

## MediaError.MEDIA_ERR_DECODE {#MediaError.MEDIA_ERR_DECODE}

```ts
const music = new Audio('/home/music/theme.dfpwm');
music.onerror = () => {
    if (music.error?.code === MediaError.MEDIA_ERR_DECODE) console.error('the file is damaged');
};
```

## MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED {#MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED}

```ts
const music = new Audio('/home/notes.txt');
music.onerror = () => console.log(music.error?.code === MediaError.MEDIA_ERR_SRC_NOT_SUPPORTED);   // true
```

## speakers {#speakers}

```ts
import audio from 'audio';

console.log(audio.speakers());          // every speaker's id
console.log(audio.speakers('left'));    // the one on the left side
```

## playNote {#playNote}

```ts
import audio from 'audio';

for (const pitch of [0, 4, 7, 12]) audio.playNote('bell', { pitch, volume: 2 });   // a chord on every speaker
```

## playSound {#playSound}

```ts
import audio from 'audio';

audio.playSound('minecraft:block.note_block.pling', { speakers: 'top', pitch: 1.5 });
```

## stop {#stop}

```ts
import audio from 'audio';

audio.stop();   // silence on every speaker
```

