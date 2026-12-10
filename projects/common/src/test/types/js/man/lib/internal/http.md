## Functions

Generated from the declarations of the native module `internal/http`.

- `request(options: HttpRequestOptions): HttpRequestHandle`: Make an HTTP request to a website, returning once it has been queued.
- `request(url: string, body?: string | ArrayBufferView | ArrayBuffer | null, headers?: Record<string, string> | null, binary?: boolean): HttpRequestHandle`: Make an HTTP request to a website, as request with the URL, body, headers and binary flag as arguments: GET, or POST with a body.
- `checkURL(address: string): boolean`: Check whether a URL may be requested, without making the request.
- `websocket(options: WebsocketOptions): WebsocketRequestHandle`: Open a WebSocket connection to a given URL, returning once it has been queued.
- `websocket(url: string, headers?: Record<string, string> | null): WebsocketRequestHandle`: Open a WebSocket connection, as websocket with the URL and headers as arguments.
