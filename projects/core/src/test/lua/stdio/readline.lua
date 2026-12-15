-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- The Lua twin of src/test/ts/stdio/readline.ts: the same editor (Java's), positions from 1.

local prelude = require("/prelude")
local eq, ok, throws, sink, source = prelude.eq, prelude.ok, prelude.throws, prelude.sink, prelude.source
local readline = require("readline")
local Key = require("tty").Key

eq(readline.async, require("readline/async"))

--- A terminal-mode interface on a fake stream; returns it with the lines it emitted.
local function open(options)
    options = options or {}
    local input = source()
    local output = sink(options.columns or 80)
    local rl = readline.createInterface({
        input = input, output = output, terminal = true, prompt = "> ",
        historySize = options.historySize, completer = options.completer,
    })
    local lines = {}
    rl:on("line", function(line) lines[#lines + 1] = line end)
    return {
        rl = rl, input = input, output = output, lines = lines,
        feed = function(data) input:feed(data) end,
    }
end

local function last(list) return list[#list] end
local function from(list, first) return { (table.unpack or unpack)(list, first) } end

-- Terminal mode puts the input in raw mode and closing restores it.
local t = open()
eq(t.input.isRaw, true)
t.feed("abc\r")
eq(t.lines, { "abc" })
eq(t.rl.history, { "abc" })

-- Line editing
t.feed("helo\27[Dl\r")
t.feed("world\27[Hx\27[F!\r")
t.feed("abc\127\r")
t.feed("abc\21d\r")
t.feed("foo bar\23\r")
t.feed("foo bar\27[1;5DX\r")
t.feed("abcdef\27[D\27[D\11\r")
t.feed("abc\1\27[3~\r")
t.feed("ab\1\6X\r")
t.feed("one two\27b\27dX\r")
eq(from(t.lines, 2), { "hello", "xworld!", "ab", "d", "foo ", "foo Xbar", "abcd", "bc", "aXb", "one X" })

-- Bracketed paste: the text is inserted as it is and its line endings accept lines.
local pasting = open({ completer = function() return { "never" }, "" end })
ok(string.find(pasting.output.out, "\27[?2004h", 1, true), "asks for bracketed paste")
pasting.feed("\27[200~a\tb\27[Dc\rsecond\27[201~!\r")
eq(pasting.lines, { "a\tb\27[Dc", "second!" })
pasting.rl:pause()
ok(pasting.output.out:sub(-8) == "\27[?2004l", "and stops while paused")

-- The cursor position accounts for the prompt and wraps at the output's width; it counts from 1.
t.rl:write("abc")
eq(t.rl:getCursorPos(), { cols = 6, rows = 1 })
eq(t.rl.cursor, 4)
t.rl:write(nil, { ctrlKey = true, code = Key.KEY_U })
eq(t.rl.line, "")
local small = open({ columns = 4 })
small.rl:write("abc")
eq(small.rl:getCursorPos(), { cols = 2, rows = 2 })

-- History: newest first, Up/Down, prefix search, consecutive duplicates collapsed, historySize
t = open({ historySize = 3 })
t.feed("one\r")
t.feed("two\r")
t.feed("two\r")
eq(t.rl.history, { "two", "one" })
t.feed("\27[A\27[A\r")
eq(last(t.lines), "one")
t.feed("t\27[A\r")
eq(last(t.lines), "two", "Up searches for what was typed")
t.feed("x\27[A\27[B\r")
eq(last(t.lines), "x", "Down past the newest entry restores the typed text")
t.feed("a\rb\rc\r")
eq(#t.rl.history, 3)
local historyEvents = 0
t.rl:on("history", function() historyEvents = historyEvents + 1 end)
t.feed("d\r")
eq(historyEvents, 1)
eq(t.rl.historyIndex, 0, "no entry shown")

-- Tab completion: the completer returns the candidates and what they complete.
local completions = { "apple", "apricot", "banana" }
t = open({
    completer = function(line)
        local found = {}
        for _, c in ipairs(completions) do
            if c:sub(1, #line) == line then found[#found + 1] = c end
        end
        return found, line
    end,
})
t.feed("b\t\r")
eq(t.lines[1], "banana")
t.feed("ap\t")
eq(t.rl.line, "ap", "no longer common prefix")
eq(string.find(t.output.out, "apricot", 1, true), nil, "the first Tab does not list")
t.feed("\t")
ok(string.find(t.output.out, "apple    apricot", 1, true), "the second Tab lists")
t.feed("r\t\r")
eq(t.lines[2], "apricot")
t = open({ completer = function() error("broken") end })
t.feed("x\t")
ok(string.find(t.output.out, "Tab completion error", 1, true), "a failing completer is reported")

-- question blocks: the keys come straight from the input and the same editor edits them; the answer is not
-- emitted as "line", but goes into the history.
t = open()
t.input:queue("Bobb\127\r")
eq(t.rl:question("Name? "), "Bob")
eq(#t.lines, 0)
eq(t.rl:getPrompt(), "> ")
eq(t.rl.history[1], "Bob")
eq(t.input.isRaw, true, "the interface's raw mode stays")
ok(string.find(t.output.out, "Name? ", 1, true), "the question is shown")
-- Text typed after a line ending waits for the next question.
t.input:queue("one\rtwo\r")
eq(t.rl:question("? "), "one")
eq(t.rl:question("? "), "two")
-- Up recalls the history in a blocking read too.
t.input:queue("\27[A\r")
eq(t.rl:question("? "), "two")
-- Ctrl+D on an empty line, and the end of input: nil and EOF.
t.input:queue("\4")
local answer, err = t.rl:question("? ")
eq(answer, nil)
eq(err.code, "EOF")
answer, err = t.rl:question("? ")
eq(err.code, "EOF")
-- Ctrl+C in a program that handles SIGINT: nil and ABORT.
local function onSigint() end
process.on("SIGINT", onSigint)
t.input:queue("half\3")
answer, err = t.rl:question("? ")
process.off("SIGINT", onSigint)
eq(answer, nil)
eq(err.code, "ABORT")
eq(t.rl.line, "", "the interrupted line is dropped")
-- A non-terminal interface reads a line as it is.
local piped = source()
local plainRl = readline.createInterface({ input = piped, output = sink(), terminal = false })
piped:queue("plain line\nnext")
eq(plainRl:question("> "), "plain line")
eq(plainRl:question("> "), "next")
eq(select(2, plainRl:question("> ")).code, "EOF")
throws(function() t.rl:question("?", function() end) end, "ERR_INVALID_ARG_TYPE")

-- readline.readline's arguments and its own history.
throws(function() readline.readline(1) end, "ERR_INVALID_ARG_TYPE")
throws(function() readline.readline("> ", { history = 1 }) end, "ERR_INVALID_ARG_TYPE")
throws(function() readline.readline("> ", { complete = "x" }) end, "ERR_INVALID_ARG_TYPE")
readline.addHistory("first")
readline.addHistory("second")
readline.addHistory("second")
readline.addHistory("")
eq(readline.history(), { "second", "first" })
local copy = readline.history()
copy[1] = "changed"
eq(readline.history()[1], "second", "history() gives a copy")

-- Ctrl+C: SIGINT if anyone listens, otherwise close
local sigints = 0
t.rl:on("SIGINT", function() sigints = sigints + 1 end)
t.feed("\3")
eq(sigints, 1)
eq(t.rl.closed, false)
local closed = 0
t = open()
t.rl:on("close", function() closed = closed + 1 end)
t.feed("\3")
eq(closed, 1)
eq(t.input.isRaw, false, "close leaves raw mode")
throws(function() t.rl:question("?") end, "ERR_USE_AFTER_CLOSE")
t.feed("ignored\r")
eq(#t.lines, 0, "a closed interface removed its listeners")

-- Ctrl+D closes on an empty line only
t = open()
t.feed("ab\1\4\r")
eq(t.lines[1], "b")
t.feed("\4")
eq(t.rl.closed, true)

-- A paused interface leaves the input (its key listeners go); prompt() resumes it.
t = open()
t.rl:pause()
eq(t.input:listenerCount("keydown"), 0)
t.feed("skipped\r")
eq(#t.lines, 0)
t.rl:prompt()
eq(t.input:listenerCount("keydown"), 1)
t.feed("seen\r")
eq(t.lines, { "seen" })

-- Rendering: typing at the end is echoed; prompt() draws the prompt at the left edge.
t = open()
t.output.out = ""
t.rl:prompt()
eq(t.output.out, "\27[1G\27[0J> \27[3G")
t.output.out = ""
t.feed("hi")
eq(t.output.out, "hi")
t.output.out = ""
t.feed("\r")
eq(t.output.out, "\r\n")

-- Non-terminal mode reads the input's lines in a task of its own and splits them (\n, \r\n, \r); the end of input
-- flushes the rest and closes.
local async = require("async")
local pipe = require("internal/pty").createPipe()
local rl = readline.createInterface({ input = require("internal/stream").ReadStream.new(pipe), terminal = false })
local plain = {}
rl:on("line", function(line) plain[#plain + 1] = line end)
pipe:write("a\nb\r\nc\rd")
pipe:write("e\n")
pipe:write("tail")
pipe:close()
async.await(1, function(done) rl:on("close", done) end)
eq(plain, { "a", "b", "c", "de", "tail" })
eq(rl.closed, true)
local input

-- readline/async: question waits in the task; closing raises in a waiting one.
local readlineAsync = require("readline/async")
local timer = require("timer")
input = source()
local rla = readlineAsync.createInterface({ input = input, output = sink(80), terminal = true })
timer.immediate(function() input:feed("yes\r") end)
eq(rla:question("Sure? "), "yes")
timer.immediate(function() rla:close() end)
local aborted = throws(function() rla:question("Again? ") end, "ABORT_ERR")
eq(aborted.name, "AbortError")
ok(getmetatable(readlineAsync.Interface).__index == readline.Interface, "async interfaces are readline interfaces")

-- The module-level cursor functions write VT sequences, positions from 1.
local cursor = sink(80)
readline.cursorTo(cursor, 3, 4)
readline.moveCursor(cursor, -1, 1)
readline.clearLine(cursor, 0)
readline.clearScreenDown(cursor)
eq(cursor.out, "\27[4;3H\27[1D\27[1B\27[2K\27[0J")

-- Keys in the kitty encoding edit the line too; releases and modifier keys alone do nothing.
t = open()
t.feed("\27[97u\27[98u\27[127u\27[57441;2u\27[99;2u\27[57441;2:3u\27[99;5:3u\27[13u")
eq(t.lines, { "aC" })
