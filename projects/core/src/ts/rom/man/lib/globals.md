# globals

What every program has without `require`, as in Node and the browser:

- `require`, `process`, `console`, `setTimeout` & co., `queueMicrotask`.
- Web standards: `fetch`, `Request`, `Response`, `Headers`, `WebSocket`, `URL`, `URLSearchParams`, `TextEncoder`,
  `TextDecoder`, `atob`, `btoa`, `structuredClone`, `AbortController`, `AbortSignal`, `Event`, `EventTarget`,
  `CustomEvent`, `DOMException`.

There is no `print` (use `console.log`) and no global `sleep` (use `require('system').sleep(ticks)` or
`await require('timers/promises').setTimeout(ms)`).
