/** The options-object form of request's arguments. */
interface HttpRequestOptions {
    /** The URL to request. */
    url: string;
    /**
     * The request body: a string (sent as UTF-8) or binary data (sent as it is). Its presence makes the default method
     * POST.
     */
    body?: string | ArrayBufferView | ArrayBuffer;
    /** Additional request headers. */
    headers?: Record<string, string> | Map<string, string>;
    /** Whether to read the response in binary mode. */
    binary?: boolean;
    /** The HTTP method, e.g. "PUT". Defaults to GET, or POST with a body. */
    method?: string;
    /** Whether to follow redirects (default true). */
    redirect?: boolean;
    /** The request timeout, in seconds. */
    timeout?: number;
}
