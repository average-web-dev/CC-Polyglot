# peripheral

Devices on the computer's sides and behind wired modems: `import peripheral from 'peripheral'`.

- `list()`: `{ id, types, path }` of every device (`monitor_3`, `/dev/monitor0`).
- `wrap(device)` returns an object with the device's methods; `find(type)` wraps every device of a type.
- `call(device, method, ...args)`, `hasType(device, type)`, `getType(device)`, `getMethods(device)`,
  `getDeviceOn(side)`.
- `on('attach' | 'detach', (id) => …)`.

A device is named by its id, its `/dev` path or the side it is on.

## See also

`peripherals`, `monitor`, `mount`, `eject`.
