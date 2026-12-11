<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# config

## Introduction {#_intro}

```ts
import config from 'config';

const settings = config.define('myprog', {
    speed: { type: 'number', default: 1, min: 0, description: 'How fast.' },
});
settings.get('speed');
settings.set('speed', 2);
```
