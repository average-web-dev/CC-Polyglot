/** The options-object form of request's arguments. */
interface HttpRequestOptions {
    url: string;
    body?: string | ArrayBufferView | ArrayBuffer;
    headers?: Record<string, string>;
    binary?: boolean;
    method?: string;
    redirect?: boolean;
    timeout?: number;
}
