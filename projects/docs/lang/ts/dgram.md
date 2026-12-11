<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# dgram

## createSocket {#createSocket}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4', (message, rinfo) => {
    console.log(`from computer ${rinfo.address}: ${message}`);
});
socket.bind(5000);
```

## BROADCAST {#BROADCAST}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.setBroadcast(true);
socket.send('anyone there?', 5000, dgram.BROADCAST, () => socket.close());
```

## Socket {#Socket}

```ts
import { Socket } from 'dgram';

const socket = new Socket({ type: 'udp4' });
socket.bind(5000);
```

## Socket.on {#Socket.on}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.on('message', (message, rinfo) => {
    socket.send({ pong: message }, rinfo.port, rinfo.address);   // answer the sender
});
socket.on('listening', () => console.log(`listening on ${socket.address().port}`));
socket.bind(7);
```

## Socket.once {#Socket.once}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.once('message', (message) => {
    console.log(`first message: ${message}`);
    socket.close();
});
socket.bind(5000);
```

## Socket.bind {#Socket.bind}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.bind(5000, () => console.log('ready'));
```

## Socket.send {#Socket.send}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.send({ cmd: 'open' }, 5000, 'lab-door', (error) => {   // an id or a hostname
    if (error) console.error(error.message);
    socket.close();
});
```

## Socket.address {#Socket.address}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.bind(0, () => console.log(`got port ${socket.address().port}`));   // 0: any free port
```

## Socket.close {#Socket.close}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.bind(5000);
setTimeout(() => socket.close(() => console.log('closed')), 30_000);
```

## Socket.setBroadcast {#Socket.setBroadcast}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.setBroadcast(true);   // without it, sending to dgram.BROADCAST fails
socket.send('ping', 5000, dgram.BROADCAST);
```

## Socket.setTTL {#Socket.setTTL}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.setTTL(0);   // only modems in range, no repeaters
socket.send('nearby only', 5000, '7');
```

## Socket.ref {#Socket.ref}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.bind(5000);
socket.unref();
process.stdin.once('data', () => socket.ref());   // keep running once the user typed something
```

## Socket.unref {#Socket.unref}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.on('message', (message) => console.log(message));
socket.bind(5000);
socket.unref();   // the socket alone does not keep the program running
```

## Socket.hasRef {#Socket.hasRef}

```ts
import dgram from 'dgram';

const socket = dgram.createSocket('udp4');
socket.bind(5000);
console.log(socket.hasRef());   // true: a bound socket keeps the program alive
```
