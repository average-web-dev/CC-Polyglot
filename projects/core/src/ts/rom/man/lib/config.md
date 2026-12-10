# config

Typed settings in `/etc/<name>.json`: `import config from 'config'`.

```
const settings = config.define('myprog', {
    speed: { type: 'number', default: 1, min: 0, description: 'How fast.' },
});
settings.get('speed');
settings.set('speed', 2);
```

Types: `boolean`, `number` (`integer`, `min`, `max`), `string` (`enum`), `array`, `object`, `any`. `get`, `set`, `unset`,
`list(prefix)` work on `name.key` paths too. A change emits `config_change` on the `system` bus.

## See also

`config` (the program), `man -s 1 config`.
