/** Options for registerAction. */
interface PocketActionOptions {
    /**
     * Give way to a normal registration of another process, and have the action again once it is gone. Defaults to
     * false.
     */
    fallback?: boolean;
}
