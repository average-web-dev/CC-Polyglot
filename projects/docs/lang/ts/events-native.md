<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Native events

## alarm {#alarm}

```ts
import system from 'system';

const dusk = system.setAlarm(18);
system.on('alarm', (id) => {
    if (id === dusk) console.log('Lights on!');
});
```

## computer_command {#computer_command}

```ts
import system from 'system';

// /ccpolyglot queue #3 open north
system.on('computer_command', (...args) => console.log(`Command: ${args.join(' ')}`));
```

## console_show {#console_show}

```ts
import system from 'system';

system.on('console_show', (console_) => console.log(`Console ${console_} is on the screen now.`));
```

## disk {#disk}

```ts
import system from 'system';

system.on('disk', (side) => console.log(`A disk was inserted into the drive on the ${side}.`));
```

## disk_eject {#disk_eject}

```ts
import system from 'system';

system.on('disk_eject', (side) => console.log(`The disk on the ${side} was taken out.`));
```

## file_transfer {#file_transfer}

```ts
import system from 'system';
import fs from 'fs';

system.on('file_transfer', (files) => {
    for (const file of files.getFiles()) {
        const content = file.readAll();
        if (content !== null) fs.writeFileSync(`/home/${file.getName()}`, content);
        file.close();
    }
});
```

## http_check {#http_check}

```ts
import system from 'system';

system.on('http_check', (url, ok, reason) => console.log(ok ? `${url} may be fetched` : `${url}: ${reason}`));
```

## http_failure {#http_failure}

```ts
import system from 'system';

system.on('http_failure', (id, url, reason, response) => {
    console.error(`${url} failed: ${reason}`);
    response?.close();
});
```

## http_success {#http_success}

```ts
import system from 'system';

system.on('http_success', (id, url, response) => {
    console.log(`${url}: ${response.getResponseCode().code}`);
    response.close();
});
```

## modem_message {#modem_message}

```ts
import system from 'system';

system.on('modem_message', (side, channel, replyChannel, message, distance) => {
    console.log(`On ${channel} via ${side}, ${distance ?? '?'} blocks away:`, message);
});
```

## monitor_resize {#monitor_resize}

```ts
import system from 'system';

system.on('monitor_resize', (side) => console.log(`The monitor on the ${side} changed its size: redraw.`));
```

## monitor_touch {#monitor_touch}

```ts
import system from 'system';

system.on('monitor_touch', (side, x, y, pixelX, pixelY) => {
    console.log(`Touched ${side} at cell ${x},${y} (pixel ${pixelX},${pixelY})`);
});
```

## peripheral {#peripheral}

```ts
import system from 'system';

system.on('peripheral', (id) => console.log(`New device: ${id}`));
```

## peripheral_detach {#peripheral_detach}

```ts
import system from 'system';

system.on('peripheral_detach', (id) => console.log(`Device gone: ${id}`));
```

## pipe_data {#pipe_data}

```ts
import system from 'system';

// The tty streams use this; a program reads process.stdin instead.
system.on('pipe_data', (pipe, data) => {
    if (data === undefined || data === null) console.log(`pipe ${pipe} ended`);
});
```

## pipe_drain {#pipe_drain}

```ts
// Writable streams turn pipe_drain into their 'drain' event: wait for it when write() says the pipe is full.
if (!process.stdout.write('x'.repeat(100_000))) {
    process.stdout.once('drain', () => console.log('\nThe pipe has room again.'));
}
```

## pipe_readable {#pipe_readable}

```ts
import system from 'system';

system.on('pipe_readable', (pipe) => console.log(`pipe ${pipe} can be read`));
```

## player_attack {#player_attack}

```ts
import system from 'system';

system.on('player_attack', (slot, item, sneaking, target) => {
    if (target == null) console.log('A swing into the air');
    else if (target.kind === 'entity') console.log(`Hit a ${target.entity!.name} with ${item ?? 'the bare hand'}`);
});
```

## player_burning {#player_burning}

```ts
import player from 'player';
import system from 'system';

// Put on the fire protection chestplate from slot 20 (38 is the chest slot) while burning, and back after.
system.on('player_burning', (burning) => player.swapItems(20, 38));
```

## player_damage {#player_damage}

```ts
import system from 'system';

system.on('player_damage', (amount, source, attacker, health) => {
    if (health < 6) console.log(`Low health after ${amount} damage from ${attacker ?? source}!`);
});
```

## player_effect {#player_effect}

```ts
import system from 'system';

system.on('player_effect', (name, change, amplifier, duration) => {
    if (change === 'removed') console.log(`${name} wore off`);
    else console.log(`${name} ${amplifier + 1} for ${duration / 20} s`);
});
```

## player_inventory {#player_inventory}

```ts
import player from 'player';
import system from 'system';

system.on('player_inventory', (slots) => {
    for (const slot of slots) {
        const item = player.getItemDetail(slot);
        if (item?.durability !== undefined && item.durability < 0.1) console.log(`The item in slot ${slot} is nearly broken`);
    }
});
```

## player_use {#player_use}

```ts
import system from 'system';

system.on('player_use', (hand, slot, item, sneaking, target) => {
    if (sneaking && target?.kind === 'block') console.log(`${target.block!.name}, ${target.distance.toFixed(1)} blocks away`);
});
```

## pocket_action {#pocket_action}

```ts
import system from 'system';

system.on('pocket_action', (action, label) => console.log(`Action ${action}: ${label}`));
```

## redstone {#redstone}

```ts
import system from 'system';

system.on('redstone', (side, strength) => {
    if (side === 'back' && strength > 0) console.log('The lever behind is on.');
});
```

## speaker_audio_empty {#speaker_audio_empty}

```ts
import system from 'system';

system.on('speaker_audio_empty', (side) => console.log(`The speaker on the ${side} wants more audio.`));
```

## task_complete {#task_complete}

```ts
import system from 'system';

system.on('task_complete', (id, success, result) => {
    if (!success) console.error(`Task ${id} failed: ${String(result)}`);
});
```

## terminate {#terminate}

```ts
import system from 'system';

// Programs usually catch SIGINT instead; terminate is the raw event behind it.
system.on('terminate', (tty) => console.log(`Ctrl+C on TTY ${tty}`));
```

## timer {#timer}

```ts
import system from 'system';

const id = system.startTimer(1);
system.on('timer', (fired) => {
    if (fired === id) console.log('One second.');
});
```

## tty_resize {#tty_resize}

```ts
import system from 'system';

system.on('tty_resize', (tty) => console.log(`TTY ${tty} has a new size.`));
```

## tty_suspend {#tty_suspend}

```ts
import system from 'system';

system.on('tty_suspend', (tty) => console.log(`Ctrl+Z on TTY ${tty}`));
```

## turtle_burner {#turtle_burner}

```ts
import system from 'system';
import turtle from 'turtle';

system.on('turtle_burner', () => {
    if (!turtle.getBurner().burning) turtle.burn();
});
```

## turtle_burnt {#turtle_burnt}

```ts
import system from 'system';

system.on('turtle_burnt', (fuel, energy, source) => console.log(`${fuel} from the ${source} gave ${energy} FE.`));
```

## turtle_inventory {#turtle_inventory}

```ts
import system from 'system';
import turtle from 'turtle';

system.on('turtle_inventory', () => {
    const empty = Array.from({ length: 16 }, (_, slot) => turtle.getItemCount(slot)).filter((n) => n === 0).length;
    if (empty === 0) console.log('The inventory is full.');
});
```

## turtle_tool_broken {#turtle_tool_broken}

```ts
import system from 'system';

system.on('turtle_tool_broken', (side, item) => console.log(`The ${item} on the ${side} broke.`));
```

## unhandled_rejection {#unhandled_rejection}

```ts
import system from 'system';

system.on('unhandled_rejection', (error) => console.error(`Forgotten promise: ${error.message}`));
Promise.reject(new Error('nobody waits for me'));
```

## websocket_closed {#websocket_closed}

```ts
import system from 'system';

system.on('websocket_closed', (id, url, reason, code) => console.log(`${url} closed (${code ?? 'no code'}): ${reason ?? ''}`));
```

## websocket_failure {#websocket_failure}

```ts
import system from 'system';

system.on('websocket_failure', (id, url, reason) => console.error(`Could not connect to ${url}: ${reason}`));
```

## websocket_message {#websocket_message}

```ts
import system from 'system';

system.on('websocket_message', (id, url, message, binary) => {
    console.log(binary ? `${(message as Uint8Array).length} bytes` : message);
});
```

## websocket_success {#websocket_success}

```ts
import system from 'system';

system.on('websocket_success', (id, url, websocket) => websocket.send('hello'));
```

## TransferredFiles.getFiles {#TransferredFiles.getFiles}

```ts
import system from 'system';

system.on('file_transfer', (files) => {
    console.log(files.getFiles().map((file) => file.getName()).join(', '));
});
```

## TransferredFile.getName {#TransferredFile.getName}

```ts
import system from 'system';

system.on('file_transfer', (files) => {
    for (const file of files.getFiles()) console.log(`Received ${file.getName()}`);
});
```

## TransferredFile.read {#TransferredFile.read}

```ts
import system from 'system';

system.on('file_transfer', (files) => {
    const [file] = files.getFiles();
    const magic = file.read(4);   // the first four bytes
    console.log(magic);
    file.close();
});
```

## TransferredFile.readAll {#TransferredFile.readAll}

```ts
import system from 'system';
import fs from 'fs';

system.on('file_transfer', (files) => {
    for (const file of files.getFiles()) {
        fs.writeFileSync(`/home/${file.getName()}`, file.readAll() ?? '');
        file.close();
    }
});
```

## TransferredFile.readLine {#TransferredFile.readLine}

```ts
import system from 'system';

system.on('file_transfer', (files) => {
    const [file] = files.getFiles();
    let line;
    while ((line = file.readLine()) !== null) console.log(line);
    file.close();
});
```

## TransferredFile.seek {#TransferredFile.seek}

```ts
import system from 'system';

system.on('file_transfer', (files) => {
    const [file] = files.getFiles();
    const size = file.seek('end');   // the position at the end: the size
    file.seek('set', 0);
    console.log(`${file.getName()}: ${size} bytes`);
    file.close();
});
```

## TransferredFile.close {#TransferredFile.close}

```ts
import system from 'system';

system.on('file_transfer', (files) => {
    for (const file of files.getFiles()) file.close();   // ignore them
});
```

## HttpResponseHandle.getResponseCode {#HttpResponseHandle.getResponseCode}

```ts
import system from 'system';

system.on('http_success', (id, url, response) => {
    const { code, message } = response.getResponseCode();
    console.log(`${code} ${message}`);   // "200 OK"
    response.close();
});
```

## HttpResponseHandle.getResponseHeaders {#HttpResponseHandle.getResponseHeaders}

```ts
import system from 'system';

system.on('http_success', (id, url, response) => {
    for (const [name, value] of response.getResponseHeaders()) console.log(`${name}: ${value}`);
    response.close();
});
```

## HttpResponseHandle.read {#HttpResponseHandle.read}

```ts
import system from 'system';

system.on('http_success', (id, url, response) => {
    console.log(response.read(16));   // the first 16 bytes or characters
    response.close();
});
```

## HttpResponseHandle.readAll {#HttpResponseHandle.readAll}

```ts
import system from 'system';

system.on('http_success', (id, url, response) => {
    console.log(response.readAll());
    response.close();
});
```

## HttpResponseHandle.readLine {#HttpResponseHandle.readLine}

```ts
import system from 'system';

system.on('http_success', (id, url, response) => {
    console.log(`First line: ${response.readLine()}`);
    response.close();
});
```

## HttpResponseHandle.seek {#HttpResponseHandle.seek}

```ts
import system from 'system';

system.on('http_success', (id, url, response) => {
    response.readAll();
    response.seek('set', 0);   // read it again from the start
    console.log(response.readLine());
    response.close();
});
```

## HttpResponseHandle.close {#HttpResponseHandle.close}

```ts
import system from 'system';

system.on('http_success', (id, url, response) => response.close());
```

## WebsocketHandle.id {#WebsocketHandle.id}

```ts
import system from 'system';

system.on('websocket_success', (id, url, websocket) => console.log(websocket.id === id));   // true
```

## WebsocketHandle.receive {#WebsocketHandle.receive}

```ts
import system from 'system';

system.on('websocket_success', (id, url, websocket) => {
    const result = websocket.receive(5);   // wait at most 5 seconds
    console.log(result.success ? result.message : result.reason);
});
```

## WebsocketHandle.send {#WebsocketHandle.send}

```ts
import system from 'system';

system.on('websocket_success', (id, url, websocket) => {
    websocket.send(JSON.stringify({ hello: 'server' }));
    websocket.send(new Uint8Array([1, 2, 3]), true);
});
```

## WebsocketHandle.close {#WebsocketHandle.close}

```ts
import system from 'system';

system.on('websocket_success', (id, url, websocket) => websocket.close(1000, 'bye'));
```

## WebsocketHandle.getResponseHeaders {#WebsocketHandle.getResponseHeaders}

```ts
import system from 'system';

system.on('websocket_success', (id, url, websocket) => {
    console.log(websocket.getResponseHeaders());
});
```

## WebsocketHandle.tryReceive {#WebsocketHandle.tryReceive}

```ts
import system from 'system';

// For a connection opened with { queue: true }, received messages are kept until taken.
system.on('websocket_success', (id, url, websocket) => {
    const kept = websocket.tryReceive();
    if (kept) console.log(kept.success && kept.message);
});
```

## WebsocketHandle.getCloseStatus {#WebsocketHandle.getCloseStatus}

```ts
import system from 'system';

system.on('websocket_success', (id, url, websocket) => {
    system.on('websocket_closed', (closedId) => {
        if (closedId === id) console.log(websocket.getCloseStatus());   // e.g. { code: 1000, reason: 'bye' }
    });
});
```
