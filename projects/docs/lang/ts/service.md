<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# service

## register {#register}

```ts
import service from 'service';

const name = service.register({
    name: 'farm',
    description: 'Harvests the wheat field',
    exec: '/home/farm.js',
    restart: 'on-failure',
    enabled: true,            // started at boot
});
service.start(name);
```

## unregister {#unregister}

```ts
import service from 'service';

service.stop('farm');
service.unregister('farm');   // removes /etc/services/farm.json
```

## list {#list}

```ts
import service from 'service';

for (const unit of service.list()) console.log(`${unit.name.padEnd(16)} ${unit.state}`);
```

## status {#status}

```ts
import service from 'service';

const farm = service.status('farm');
if (farm.state === 'failed') console.error(`farm failed with exit code ${farm.exitCode}`);
```

## start {#start}

```ts
import service from 'service';

service.start('gps-host');
```

## stop {#stop}

```ts
import service from 'service';

service.stop('rednet-repeat');
```

## restart {#restart}

```ts
import service from 'service';

service.restart('farm');   // after changing its program
```

## reload {#reload}

```ts
import service from 'service';

service.reload('farm');   // the service's 'reload' listeners run
```

## enable {#enable}

```ts
import service from 'service';

service.enable('gps-host');   // start it at every boot
```

## disable {#disable}

```ts
import service from 'service';

service.disable('gps-host');
```

## logs {#logs}

```ts
import service from 'service';

for (const line of service.logs('farm', 20)) console.log(line);
```

## ready {#ready}

```ts
import service from 'service';
import dgram from 'dgram';

// A `type: 'notify'` service says when it can take requests.
const socket = dgram.createSocket('udp4');
socket.bind(5000, () => service.ready());
```

## current {#current}

```ts
import service from 'service';

const name = service.current();
console.log(name === undefined ? 'started by hand' : `running as the service ${name}`);
```

## on {#on}

```ts
import service from 'service';
import config from 'config';

let rows = config.get('farm.rows') as number;
service.on('reload', () => (rows = config.get('farm.rows') as number));
service.on('stop', () => console.log('stopping after this row'));
```

## off {#off}

```ts
import service from 'service';

const onStop = () => console.log('stopping');
service.on('stop', onStop);
service.off('stop', onStop);
```
