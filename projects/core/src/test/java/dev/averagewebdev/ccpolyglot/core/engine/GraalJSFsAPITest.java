// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine;

import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.core.apis.FSAPI;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.MemoryMount;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.test.core.apis.BasicApiEnvironment;
import dev.averagewebdev.ccpolyglot.test.core.computer.BasicEnvironment;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The native {@code internal/fs}: Node's operations, each defined once (blocking), their options, Node-style
 * errors, and argument errors worded as Node's.
 */
class GraalJSFsAPITest {
    private static final String TICK = "cc:js-tick";

    /** Helper prepended to every bios: runs {@code fn} and records {@code name:ok} or {@code name:<error message>}. */
    private static final String PRELUDE = """
        var fs = require('internal/fs');
        var probe = require('probe');
        function check(name, fn) {
            try { fn(); probe.record(name + ':ok'); } catch (e) { probe.record(name + ':' + e.message); }
        }
        """;

    private final GraalJSMachineBuilder.Recorder probe = new GraalJSMachineBuilder.Recorder();

    private IMachine machine(String bios) throws Exception {
        var fileSystem = new FileSystem("hdd", new MemoryMount());
        fileSystem.mountRom("rom", "rom", new MemoryMount().addFile("readme.txt", "hello"));
        var fsApi = new FSAPI(new BasicApiEnvironment(new BasicEnvironment()) {
            @Override
            public FileSystem getFileSystem() {
                return fileSystem;
            }

            @Override
            public void queueEvent(String event, @Nullable Object... args) {
            }
        });
        fsApi.startup();

        return new GraalJSMachineBuilder()
            .api(fsApi)
            .api(probe, probe.methods())
            // pause() parks the caller until the next tick, standing in for any blocking API.
            .api("sleepy", Map.of("pause", (target, context, args) -> MethodResult.yield()))
            .bios(PRELUDE + bios)
            .build();
    }

    private static void run(IMachine machine, @Nullable String event) {
        var result = machine.handleEvent(event, null);
        assertFalse(result.isError(), "machine should not error: " + result.getMessage());
    }

    @Test
    void mkdir_requires_parent_unless_recursive() throws Exception {
        var machine = machine("""
            check('nested', function () { fs.mkdir('a/b'); });
            check('nested-recursive', function () { fs.mkdir('a/b', { recursive: true }); });
            check('exists', function () { fs.mkdir('a'); });
            check('exists-recursive', function () { fs.mkdir('a/b', { recursive: true }); });
            check('child', function () { fs.mkdir('a/c'); });
            """);
        try {
            run(machine, null);
            assertEquals(List.of(
                "nested:ENOENT: no such file or directory, mkdir '/a/b'",
                "nested-recursive:ok",
                "exists:EEXIST: file already exists, mkdir '/a'",
                "exists-recursive:ok",
                "child:ok"
            ), probe.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void rm_honours_recursive_and_force() throws Exception {
        var machine = machine("""
            fs.mkdir('d');
            fs.writeFile('d/f.txt', 'x');
            fs.writeFile('g.txt', 'x');
            check('missing', function () { fs.rm('nope'); });
            check('missing-force', function () { fs.rm('nope', { force: true }); });
            check('dir', function () { fs.rm('d'); });
            check('dir-force', function () { fs.rm('d', { force: true }); });
            check('file', function () { fs.rm('g.txt'); });
            check('dir-recursive', function () { fs.rm('d', { recursive: true }); });
            probe.record('left:' + fs.readdir('').join(','));
            """);
        try {
            run(machine, null);
            assertEquals(List.of(
                "missing:ENOENT: no such file or directory, rm '/nope'",
                "missing-force:ok",
                "dir:EISDIR: illegal operation on a directory, rm '/d'",
                "dir-force:EISDIR: illegal operation on a directory, rm '/d'",
                "file:ok",
                "dir-recursive:ok",
                "left:rom"
            ), probe.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void cp_copies_directories_only_when_recursive() throws Exception {
        var machine = machine("""
            fs.mkdir('src');
            fs.writeFile('src/f.txt', 'x');
            check('dir', function () { fs.cp('src', 'dst'); });
            check('copyFile-dir', function () { fs.copyFile('src', 'dst'); });
            check('dir-recursive', function () { fs.cp('src', 'dst', { recursive: true }); });
            check('file', function () { fs.copyFile('src/f.txt', 'g.txt'); });
            probe.record('copied:' + fs.readFile('dst/f.txt', 'utf8') + fs.readFile('g.txt', 'utf8'));
            """);
        try {
            run(machine, null);
            assertEquals(List.of(
                "dir:EISDIR: illegal operation on a directory, cp '/src' -> '/dst'",
                "copyFile-dir:EISDIR: illegal operation on a directory, copyfile '/src' -> '/dst'",
                "dir-recursive:ok",
                "file:ok",
                "copied:xx"
            ), probe.values);
        } finally {
            machine.close();
        }
    }

    /** Run a bios and return what it recorded, failing if the machine errors. */
    private List<Object> runSync(String bios) throws Exception {
        var machine = machine(bios);
        try {
            run(machine, null);
            return List.copyOf(probe.values);
        } finally {
            machine.close();
        }
    }

    @Test
    void errors_carry_node_codes() throws Exception {
        var values = runSync("""
            function code(name, fn) {
                try { fn(); probe.record(name + ':ok'); }
                catch (e) { probe.record(name + ':' + e.code + ':' + e.syscall + ':' + e.path + ':' + e.errno + (e.dest ? ':' + e.dest : '')); }
            }
            fs.mkdir('d');
            fs.writeFile('d/f.txt', 'x');
            fs.writeFile('g.txt', 'x');
            code('read-missing', function () { fs.readFile('nope.txt'); });
            code('read-dir', function () { fs.readFile('d'); });
            code('readdir-file', function () { fs.readdir('g.txt'); });
            code('mkdir-exists', function () { fs.mkdir('d'); });
            code('mkdir-under-file', function () { fs.mkdir('g.txt/x', { recursive: true }); });
            code('rmdir-nonempty', function () { fs.rmdir('d'); });
            code('rmdir-file', function () { fs.rmdir('g.txt'); });
            code('unlink-dir', function () { fs.unlink('d'); });
            code('write-rom', function () { fs.writeFile('rom/x.txt', 'x'); });
            code('rm-rom', function () { fs.rm('rom/readme.txt'); });
            code('write-no-parent', function () { fs.writeFile('missing/x.txt', 'x'); });
            code('rename-missing', function () { fs.rename('nope', 'other'); });
            code('copy-excl', function () { fs.copyFile('g.txt', 'd/f.txt', fs.constants.COPYFILE_EXCL); });
            code('stat-missing', function () { fs.stat('nope'); });
            code('access-rom-w', function () { fs.access('rom/readme.txt', fs.constants.W_OK); });
            code('access-rom-r', function () { fs.access('rom/readme.txt', fs.R_OK); });
            code('realpath-missing', function () { fs.realpath('nope'); });
            """);
        assertEquals(List.of(
            "read-missing:ENOENT:open:/nope.txt:-2",
            "read-dir:EISDIR:read:/d:-21",
            "readdir-file:ENOTDIR:scandir:/g.txt:-20",
            "mkdir-exists:EEXIST:mkdir:/d:-17",
            "mkdir-under-file:ENOTDIR:mkdir:/g.txt/x:-20",
            "rmdir-nonempty:ENOTEMPTY:rmdir:/d:-39",
            "rmdir-file:ENOTDIR:rmdir:/g.txt:-20",
            "unlink-dir:EISDIR:unlink:/d:-21",
            "write-rom:EROFS:open:/rom/x.txt:-30",
            "rm-rom:EROFS:rm:/rom/readme.txt:-30",
            "write-no-parent:ENOENT:open:/missing/x.txt:-2",
            "rename-missing:ENOENT:rename:/nope:-2:/other",
            "copy-excl:EEXIST:copyfile:/g.txt:-17:/d/f.txt",
            "stat-missing:ENOENT:stat:/nope:-2",
            "access-rom-w:EROFS:access:/rom/readme.txt:-30",
            "access-rom-r:ok",
            "realpath-missing:ENOENT:realpath:/nope:-2"
        ), values);
    }

    @Test
    void read_and_write_accept_options_objects() throws Exception {
        var values = runSync("""
            fs.writeFile('a.txt', 'héllo', { encoding: 'utf8' });
            probe.record('utf8:' + fs.readFile('a.txt', { encoding: 'utf8', flag: 'r' }));
            probe.record('latin1:' + fs.readFile('a.txt', 'latin1').length);
            probe.record('hex:' + fs.readFile('a.txt', 'hex'));
            fs.writeFile('b.bin', [104, 105]);
            probe.record('bytes:' + fs.readFile('b.bin', 'utf8'));
            fs.writeFile('b.bin', new Uint8Array([0, 255, 104]));
            var raw = fs.readFile('b.bin');
            probe.record('raw:' + (raw instanceof Uint8Array) + ':' + raw + ':' + fs.readFile('b.bin', { encoding: null }).length);
            fs.writeFile('b.bin', new Int8Array([-1]).buffer);
            fs.appendFile('b.bin', new DataView(new Uint8Array([7, 8, 9]).buffer, 1));
            probe.record('views:' + fs.readFile('b.bin'));
            fs.writeFile('c.txt', 'aGk=', 'base64');
            probe.record('base64:' + fs.readFile('c.txt', 'utf8') + ':' + fs.readFile('c.txt', 'base64'));
            fs.writeFile('a.txt', '!', { flag: 'a' });
            fs.appendFile('a.txt', '?', { encoding: 'utf8' });
            probe.record('append:' + fs.readFile('a.txt', 'utf8'));
            probe.record('latin1-string:' + fs.readFile('b.bin', 'latin1').charCodeAt(0));
            check('wx', function () { fs.writeFile('a.txt', 'x', { flag: 'wx' }); });
            check('bad-flag', function () { fs.writeFile('a.txt', 'x', { flag: 'r' }); });
            check('bad-encoding', function () { fs.readFile('a.txt', 'utf32'); });
            """);
        assertEquals(List.of(
            "utf8:héllo",
            "latin1:6",
            "hex:68c3a96c6c6f",
            "bytes:hi",
            "raw:true:0,255,104:3",
            "views:255,8,9",
            "base64:hi:aGk=",
            "append:héllo!?",
            "latin1-string:255",
            "wx:EEXIST: file already exists, open '/a.txt'",
            "bad-flag:The argument 'flags' is invalid. Received 'r'",
            "bad-encoding:The argument 'encoding' is invalid encoding. Received 'utf32'"
        ), values);
    }

    @Test
    void readdir_with_file_types_and_recursive() throws Exception {
        var values = runSync("""
            fs.mkdir('d/e', { recursive: true });
            fs.writeFile('d/f.txt', 'x');
            fs.writeFile('d/e/g.txt', 'x');
            var dirents = fs.readdir('d', { withFileTypes: true });
            probe.record(dirents.map(function (d) {
                return d.name + ':' + d.parentPath + ':' + d.isDirectory() + ':' + d.isFile() + ':' + d.isSymbolicLink();
            }).join(','));
            probe.record('recursive:' + fs.readdir('d', { recursive: true }).join(','));
            """);
        assertEquals(List.of("e:/d:true:false:false,f.txt:/d:false:true:false", "recursive:e,e/g.txt,f.txt"), values);
    }

    @Test
    void stat_has_node_methods() throws Exception {
        var values = runSync("""
            fs.writeFile('a.txt', 'hello');
            var f = fs.stat('a.txt');
            var d = fs.lstat('rom');
            probe.record(f.isFile() + ':' + f.isDirectory() + ':' + f.size + ':' + (f.mode & 0x1ff).toString(8) + ':' + f.readOnly);
            probe.record(d.isFile() + ':' + d.isDirectory() + ':' + (d.mode & 0x1ff).toString(8) + ':' + d.readOnly);
            probe.record('date:' + (typeof new Date(f.mtimeMs).getTime()));
            probe.record('missing:' + fs.stat('nope', { throwIfNoEntry: false }));
            """);
        assertEquals(List.of("true:false:5:644:false", "false:true:555:true", "date:number", "missing:undefined"), values);
    }

    @Test
    void mkdir_recursive_returns_first_created_path() throws Exception {
        var values = runSync("""
            probe.record('first:' + fs.mkdir('a/b/c', { recursive: true }));
            probe.record('again:' + fs.mkdir('a/b/c', { recursive: true }));
            probe.record('partial:' + fs.mkdir('a/x/y', { recursive: true }));
            probe.record('plain:' + fs.mkdir('z'));
            """);
        assertEquals(List.of("first:/a", "again:undefined", "partial:/a/x", "plain:undefined"), values);
    }

    @Test
    void rename_and_copy_overwrite_like_node() throws Exception {
        var values = runSync("""
            fs.writeFile('a.txt', 'A');
            fs.writeFile('b.txt', 'B');
            fs.rename('a.txt', 'b.txt');
            probe.record('rename:' + fs.exists('a.txt') + ':' + fs.readFile('b.txt', 'utf8'));
            fs.writeFile('c.txt', 'C');
            fs.copyFile('c.txt', 'b.txt');
            probe.record('copyFile:' + fs.readFile('b.txt', 'utf8'));
            fs.mkdir('src/sub', { recursive: true });
            fs.writeFile('src/sub/f.txt', 'new');
            fs.mkdir('dst/sub', { recursive: true });
            fs.writeFile('dst/sub/f.txt', 'old');
            fs.writeFile('dst/keep.txt', 'keep');
            fs.cp('src', 'dst', { recursive: true, force: false });
            probe.record('no-force:' + fs.readFile('dst/sub/f.txt', 'utf8'));
            check('errorOnExist', function () { fs.cp('src', 'dst', { recursive: true, force: false, errorOnExist: true }); });
            fs.cp('src', 'dst', { recursive: true });
            probe.record('merged:' + fs.readFile('dst/sub/f.txt', 'utf8') + ':' + fs.readFile('dst/keep.txt', 'utf8'));
            fs.cp('c.txt', 'deep/er/c.txt');
            probe.record('parents:' + fs.readFile('deep/er/c.txt', 'utf8'));
            check('into-self', function () { fs.cp('src', 'src/sub/x', { recursive: true }); });
            """);
        assertEquals(List.of(
            "rename:false:A",
            "copyFile:C",
            "no-force:old",
            "errorOnExist:EEXIST: file already exists, cp '/src/sub/f.txt' -> '/dst/sub/f.txt'",
            "merged:new:keep",
            "parents:C",
            "into-self:EINVAL: invalid argument, cp '/src' -> '/src/sub/x'"
        ), values);
    }

    @Test
    void constants_and_node_style_usage() throws Exception {
        var values = runSync("""
            probe.record('constants:' + fs.constants.F_OK + fs.constants.R_OK + fs.constants.W_OK + fs.constants.X_OK
                + ':' + fs.constants.COPYFILE_EXCL + ':' + fs.F_OK);
            // A typical Node snippet: create a config dir, write JSON, read it back.
            var dir = '/etc/app';
            if (!fs.exists(dir)) fs.mkdir(dir, { recursive: true });
            fs.writeFile(dir + '/config.json', JSON.stringify({ a: 1 }), 'utf8');
            var cfg = JSON.parse(fs.readFile(dir + '/config.json', 'utf8'));
            probe.record('json:' + cfg.a);
            try { fs.readFile('/nope.json'); } catch (e) { if (e.code === 'ENOENT') probe.record('enoent-handled'); }
            probe.record('realpath:' + fs.realpath('etc/./app/../app'));
            fs.unlink(dir + '/config.json');
            fs.rmdir(dir);
            probe.record('left:' + fs.readdir('/etc').length);
            """);
        assertEquals(List.of("constants:0421:1:0", "json:1", "enoent-handled", "realpath:/etc/app", "left:0"), values);
    }

    @Test
    void argument_errors_read_like_node() throws Exception {
        var values = runSync("""
            function bad(name, fn) {
                try { fn(); probe.record(name + ':ok'); }
                catch (e) { probe.record(name + ':' + e.name + ':' + e.code + ':' + e.message); }
            }
            fs.writeFile('a.txt', 'x');
            bad('path', function () { fs.readFile(5); });
            bad('missing-path', function () { fs.readFile(); });
            bad('options', function () { fs.readFile('a.txt', 5); });
            bad('option-encoding', function () { fs.readFile('a.txt', { encoding: 'nope' }); });
            bad('option-type', function () { fs.rm('a.txt', { recursive: 'yes' }); });
            bad('null-options', function () { fs.rm('a.txt', null); });
            bad('mode-range', function () { fs.copyFile('a.txt', 'b.txt', 8); });
            bad('mode-integer', function () { fs.copyFile('a.txt', 'b.txt', 1.5); });
            bad('data', function () { fs.writeFile('a.txt', {}); });
            bad('data-item', function () { fs.writeFile('a.txt', [1, 'x']); });
            bad('data-hex', function () { fs.writeFile('a.txt', 'zz', 'hex'); });
            bad('mkdir-mode', function () { fs.mkdir('m', 0o755); });
            bad('mkdir-options', function () { fs.mkdir('m', 'x'); });
            """);
        assertEquals(List.of(
            "path:TypeError:ERR_INVALID_ARG_TYPE:The \"path\" argument must be of type string. Received type number (5)",
            "missing-path:TypeError:ERR_INVALID_ARG_TYPE:The \"path\" argument must be of type string. Received undefined",
            "options:TypeError:ERR_INVALID_ARG_TYPE:The \"options\" argument must be of type string or an instance of Object. Received type number (5)",
            "option-encoding:TypeError:ERR_INVALID_ARG_VALUE:The argument 'encoding' is invalid encoding. Received 'nope'",
            "option-type:TypeError:ERR_INVALID_ARG_TYPE:The \"options.recursive\" property must be of type boolean. Received type string ('yes')",
            "null-options:ok",
            "mode-range:RangeError:ERR_OUT_OF_RANGE:The value of \"mode\" is out of range. It must be >= 0 && <= 7. Received 8",
            "mode-integer:RangeError:ERR_OUT_OF_RANGE:The value of \"mode\" is out of range. It must be an integer. Received 1.5",
            "data:TypeError:ERR_INVALID_ARG_TYPE:The \"data\" argument must be of type string or an instance of Uint8Array or Array. Received an instance of Object",
            "data-item:TypeError:ERR_INVALID_ARG_TYPE:The \"data[1]\" argument must be of type number. Received type string ('x')",
            "data-hex:TypeError:ERR_INVALID_ARG_VALUE:The argument 'data' is not valid hex. Received 'zz'",
            "mkdir-mode:ok",
            "mkdir-options:TypeError:ERR_INVALID_ARG_TYPE:The \"options\" argument must be of type number or an instance of Object. Received type string ('x')"
        ), values);
    }
}
