interface HTTPAPI {
    /** Make an HTTP request to a website, returning once it has been queued. */
    request(options: HttpRequestOptions): HttpRequestHandle;
    /** Make an HTTP request to a website, as request with the URL, body, headers and binary flag as arguments: GET, or POST with a body. */
    request(url: string, body?: string | ArrayBufferView | ArrayBuffer | null, headers?: Record<string, string> | null, binary?: boolean): HttpRequestHandle;
    /** Check whether a URL may be requested, without making the request. */
    checkURL(address: string): boolean;
    /** Open a WebSocket connection to a given URL, returning once it has been queued. */
    websocket(options: WebsocketOptions): WebsocketRequestHandle;
    /** Open a WebSocket connection, as websocket with the URL and headers as arguments. */
    websocket(url: string, headers?: Record<string, string> | null): WebsocketRequestHandle;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/http"): HTTPAPI;
declare module "internal/http" { const http: HTTPAPI; export = http; }
