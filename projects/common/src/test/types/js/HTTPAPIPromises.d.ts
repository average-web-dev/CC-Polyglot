/** The `internal/http/promises` module: `internal/http` with every function returning a promise instead of blocking. */
interface HTTPAPIPromises {
    /** Make an HTTP request to a website, returning once it has been queued. */
    request(options: HttpRequestOptions): Promise<HttpRequestHandlePromises>;
    /** Make an HTTP request to a website, as request with the URL, body, headers and binary flag as arguments: GET, or POST with a body. */
    request(url: string, body?: string | ArrayBufferView | ArrayBuffer | null, headers?: Record<string, string> | null, binary?: boolean): Promise<HttpRequestHandlePromises>;
    /** Check whether a URL may be requested, without making the request. */
    checkURL(address: string): Promise<boolean>;
    /** Open a WebSocket connection to a given URL, returning once it has been queued. */
    websocket(options: WebsocketOptions): Promise<WebsocketRequestHandlePromises>;
    /** Open a WebSocket connection, as websocket with the URL and headers as arguments. */
    websocket(url: string, headers?: Record<string, string> | null): Promise<WebsocketRequestHandlePromises>;
}
declare function require(id: "internal/http/promises"): HTTPAPIPromises;
declare module "internal/http/promises" { const httpPromises: HTTPAPIPromises; export = httpPromises; }
