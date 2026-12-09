# peripheral

Devices on the computer's sides and behind wired modems: `import peripheral from 'peripheral'`.

- `list()`: `{ id, uuid, types, path }` of every device (`monitor_3`, `/dev/monitor0`).
- `wrap(device)` returns an object with the device's methods; `find(type)` wraps every device of a type.
- `call(device, method, ...args)`, `hasType(device, type)`, `getType(device)`, `getMethods(device)`,
  `getDeviceOn(side)`, `getUuid(device)`.
- `on('attach' | 'detach', (id) => …)`.

A device is named by its id, its UUID, its `/dev` path (`/dev/monitor0`, `/dev/by-uuid/<uuid>`) or the side it is
on. The id and the UUID are stored with the device: a block keeps them until it is broken, a turtle or pocket upgrade
while it is equipped. The UUID is random, like a Linux file system's.

## See also

`peripherals`, `monitor`, `mount`, `eject`.
