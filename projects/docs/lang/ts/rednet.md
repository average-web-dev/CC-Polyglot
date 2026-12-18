<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# rednet

## CHANNEL_BROADCAST {#CHANNEL_BROADCAST}

```ts
import rednet from 'rednet';
import rednetPromises from 'rednet/promises';

// A CC message to everyone names CHANNEL_BROADCAST as its recipient.
const message = await rednetPromises.receive({ protocol: 'news' });
console.log(`${message?.sender} on ${rednet.CHANNEL_BROADCAST}: ${message?.message}`);
```

## CHANNEL_REPEAT {#CHANNEL_REPEAT}

```ts
import peripheral from 'peripheral';
import rednet from 'rednet';

// Every rednet message also goes out on the repeat channel: watch it on a modem.
const [modem] = peripheral.find('modem');
modem.open(rednet.CHANNEL_REPEAT);
```

## MAX_ID_CHANNELS {#MAX_ID_CHANNELS}

```ts
import rednet from 'rednet';
import system from 'system';

// The channel CC's rednet sends this computer's messages on.
console.log(system.getComputerID() % rednet.MAX_ID_CHANNELS);
```

## on {#on}

```ts
import rednet from 'rednet';

rednet.on('message', ({ sender, message, protocol }) => {
    console.log(`${sender} (${protocol ?? 'no protocol'}): ${JSON.stringify(message)}`);
});
```

## off {#off}

```ts
import rednet from 'rednet';

const log = (m: { sender: number; message: unknown }) => console.log(m.sender, m.message);
rednet.on('message', log);
setTimeout(() => rednet.off('message', log), 60_000);   // listen for a minute
```

## host {#host}

```ts
import rednet from 'rednet';

rednet.host('chat', 'lobby');   // lookup('chat', 'lobby') now finds this computer
```

## unhost {#unhost}

```ts
import rednet from 'rednet';

rednet.host('chat', 'lobby');
process.on('exit', () => rednet.unhost('chat'));
```

## send {#send}

```ts
import rednet from 'rednet/promises';

const server = await rednet.lookup('chat', 'lobby');
if (server !== undefined) await rednet.send(server, { text: 'hello' }, 'chat');
```

## broadcast {#broadcast}

```ts
import rednet from 'rednet/promises';

await rednet.broadcast({ alarm: 'creeper in the base' }, 'alarm');
```

## receive {#receive}

```ts
import rednet from 'rednet/promises';

const reply = await rednet.receive({ protocol: 'chat', timeout: 5 });
if (reply === null) console.log('no answer within 5 seconds');
else console.log(`${reply.sender}: ${reply.message}`);
```

## lookup {#lookup}

```ts
import rednet from 'rednet/promises';

const lobby = await rednet.lookup('chat', 'lobby');    // the first host called lobby
const everyone = await rednet.lookup('chat');          // every chat host
console.log(lobby, everyone);
```
