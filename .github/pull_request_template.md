## A quick checklist
 - If there's a existing issue, please link to it. If not, provide fill out the same information you would in a normal issue - reproduction steps for bugs, rationale for use-case.
 - If you're working on the ROM or the JS runtime, try to write a few test cases so we can ensure everything continues to work in the future. ROM library tests live in `projects/core/src/test/ts/stdio` and run with `./gradlew :core:test`; gametests live in `projects/common/src/testMod` and run with `./gradlew runGametest`.
