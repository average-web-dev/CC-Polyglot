# redstone

The computer's redstone signals (also `rs`): `import redstone from 'redstone'`.

- `getSides()`; `getInput(side)`, `getAnalogInput(side)` (0-15).
- `setOutput(side, on)`, `setAnalogOutput(side, strength)`, `getOutput`, `getAnalogOutput`.
- Bundled cables: `getBundledInput(side)`, `setBundledOutput(side, { [dye]: on })` (dyes from `color.Dye`).

A change of an input queues a `redstone` event on the `system` bus.

## See also

`redstone` (the program).
