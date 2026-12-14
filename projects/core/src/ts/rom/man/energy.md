## Output

```
Energy: 4200 / 20000 (21 %)
Moves: 42 (100 each)
```

The energy is in FE, as `turtle.getEnergy()` reports it. When the server lets turtles move for free (`need_fuel` off),
the second line says that moving needs no energy; the turtle still uses its energy for everything else.

With `--json` it prints one line for scripts:

```json
{"energy":4200,"capacity":20000,"perMove":100,"moves":42,"needed":true}
```

`moves` is `null` when a move costs nothing.

## See also

`refuel` fills the turtle up through its burner; `man turtle` describes the energy and burner functions of the `turtle`
module.
