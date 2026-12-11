// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import dev.averagewebdev.ccpolyglot.core.util.Nullability;
import org.jspecify.annotations.Nullable;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime.Notice;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The kernel's process model without an engine: {@link FakeRuntime}s record what the kernel decided.
 */
class KernelTest {
    /** A runtime that records the kernel's calls as strings. */
    static final class FakeRuntime implements ProcessRuntime {
        final List<String> calls;
        final int pid;
        final List<Notice> wakes = new ArrayList<>();
        boolean running = true;

        FakeRuntime(List<String> calls, int pid) {
            this.calls = calls;
            this.pid = pid;
        }

        @Override
        public boolean terminate(Signal signal) {
            calls.add(pid + " terminate " + signal);
            return running;
        }

        @Override
        public void stop() {
            calls.add(pid + " stop");
        }

        @Override
        public void resume() {
            calls.add(pid + " resume");
        }

        @Override
        public void signal(Signal signal) {
            calls.add(pid + " signal " + signal);
        }

        @Override
        public void interrupt() {
            calls.add(pid + " interrupt");
        }

        @Override
        public boolean close() {
            calls.add(pid + " close");
            return running;
        }

        @Override
        public void wake(Notice notice) {
            wakes.add(notice);
        }
    }

    private final List<String> calls = new ArrayList<>();
    private int visible = 7;
    private final Kernel kernel = new Kernel(() -> visible);

    private static Kernel.Spawn spawn(String... argv) {
        return new Kernel.Spawn(List.of(argv), "/", false, null, false, null, null);
    }

    private static Kernel.Spawn session(@Nullable Integer tty, String... argv) {
        return new Kernel.Spawn(List.of(argv), "/", true, tty, false, null, null);
    }

    private static Kernel.Spawn group(String... argv) {
        return new Kernel.Spawn(List.of(argv), "/", false, null, true, null, null);
    }

    /** Spawn, start and attach a process. */
    private int run(int parent, Kernel.Spawn request) {
        var pid = kernel.spawn(parent, request);
        assertTrue(kernel.start(pid));
        assertNull(kernel.attach(pid, new FakeRuntime(calls, pid)));
        return pid;
    }

    @Test
    void rootProcess() {
        var root = kernel.process(Kernel.ROOT);
        assertNotNull(root);
        assertEquals(List.of("bash"), root.argv());
        assertEquals("/", root.cwd());
        assertNull(root.tty());
        assertFalse(kernel.kill(Kernel.ROOT, Signal.SIGKILL), "the root cannot be signalled");
        assertEquals(-1, kernel.exit(Kernel.ROOT));
        assertNotNull(kernel.process(Kernel.ROOT));
    }

    @Test
    void createdProcessesAreNotListedUntilStarted() {
        var pid = kernel.spawn(Kernel.ROOT, spawn("ls"));
        assertEquals(1, pid);
        assertNull(kernel.process(pid));
        assertNotNull(kernel.lookup(pid));
        assertFalse(kernel.kill(pid, Signal.SIGTERM));
        assertEquals(List.of(0), kernel.processes().stream().map(KernelProcess::pid).toList());

        kernel.start(pid);
        assertEquals(List.of(0, 1), kernel.processes().stream().map(KernelProcess::pid).toList());
        assertFalse(kernel.start(pid), "started once");
    }

    @Test
    void childrenInheritGroupSessionAndTty() {
        var shell = run(Kernel.ROOT, session(3, "bash"));
        var shellProcess = kernel.process(shell);
        assertNotNull(shellProcess);
        assertEquals(shell, shellProcess.sid());
        assertEquals(shell, shellProcess.pgid());
        assertEquals(3, shellProcess.tty());
        assertEquals(shell, kernel.foreground(3));

        var child = run(shell, spawn("cat"));
        var childProcess = kernel.process(child);
        assertNotNull(childProcess);
        assertEquals(shell, childProcess.ppid());
        assertEquals(shell, childProcess.pgid());
        assertEquals(shell, childProcess.sid());
        assertEquals(3, childProcess.tty());

        var command = run(shell, group("vi"));
        assertEquals(command, kernel.process(command).pgid());
        var piped = run(shell, new Kernel.Spawn(List.of("wc"), "/", false, null, false, command, null));
        assertEquals(command, kernel.process(piped).pgid());
    }

    @Test
    void aSecondSessionOnATtyJoinsTheFirst() {
        var shell = run(Kernel.ROOT, session(3, "bash"));
        var other = run(Kernel.ROOT, session(3, "monitor-program"));
        var process = kernel.process(other);
        assertEquals(shell, process.sid(), "joins the session that controls the TTY");
        assertEquals(other, process.pgid(), "as a group of its own");
        assertEquals(shell, kernel.foreground(3), "in the background");

        var service = run(Kernel.ROOT, session(null, "gps-host"));
        assertEquals(service, kernel.process(service).sid());
        assertNull(kernel.process(service).tty());
    }

    @Test
    void ttyUsersAndRelease() {
        var shell = run(Kernel.ROOT, session(3, "bash"));
        var child = run(shell, spawn("cat"));
        assertTrue(kernel.inUse(3));
        assertEquals(-1, kernel.exit(child));
        assertTrue(kernel.inUse(3));
        assertEquals(3, kernel.exit(shell), "the last user releases the TTY");
        assertFalse(kernel.inUse(3));
        assertNull(kernel.foreground(3), "the session gave up the TTY");
        assertNull(kernel.process(shell));
    }

    @Test
    void foregroundDecidesInput() {
        var shell = run(Kernel.ROOT, session(3, "bash"));
        var command = run(shell, group("vi"));
        var background = run(shell, group("sleep"));
        kernel.setForeground(3, command);
        assertTrue(kernel.acceptsInput(3, command));
        assertFalse(kernel.acceptsInput(3, background));
        assertFalse(kernel.acceptsInput(3, shell));
        assertTrue(kernel.acceptsInput(4, background), "a TTY nobody controls");
        assertTrue(kernel.acceptsInput(3, 99), "an unknown process");
    }

    @Test
    void defaultActions() {
        var pid = run(Kernel.ROOT, spawn("prog"));

        assertTrue(kernel.kill(pid, Signal.SIGTSTP));
        assertTrue(kernel.process(pid).stopped());
        assertTrue(kernel.kill(pid, Signal.SIGSTOP), "stopping twice does nothing");
        assertTrue(kernel.kill(pid, Signal.SIGCONT));
        assertFalse(kernel.process(pid).stopped());
        assertTrue(kernel.kill(pid, Signal.SIGTERM));
        assertEquals(List.of(pid + " stop", pid + " resume", pid + " terminate SIGTERM"), calls);
        assertEquals(List.of(
            new ChildStatus(pid, ChildStatus.STOPPED, 0, null), new ChildStatus(pid, ChildStatus.CONTINUED, 0, null)
        ), kernel.reap(Kernel.ROOT), "the parent learns of it");
    }

    @Test
    void caughtSignalsRunListeners() {
        var pid = run(Kernel.ROOT, spawn("prog"));
        kernel.catchSignal(pid, Signal.SIGTERM, true);
        kernel.catchSignal(pid, Signal.SIGTSTP, true);
        kernel.catchSignal(pid, Signal.SIGCONT, true);
        kernel.catchSignal(pid, Signal.SIGKILL, true);
        kernel.kill(pid, Signal.SIGTERM);
        kernel.kill(pid, Signal.SIGTSTP);
        kernel.kill(pid, Signal.SIGSTOP);
        kernel.kill(pid, Signal.SIGCONT);
        kernel.kill(pid, Signal.SIGKILL);
        assertEquals(List.of(
            pid + " signal SIGTERM", pid + " signal SIGTSTP", pid + " stop", pid + " resume", pid + " signal SIGCONT",
            pid + " terminate SIGKILL"
        ), calls, "SIGKILL and SIGSTOP cannot be caught; SIGCONT continues anyway");

        kernel.catchSignal(pid, Signal.SIGTERM, false);
        calls.clear();
        kernel.kill(pid, Signal.SIGTERM);
        assertEquals(List.of(pid + " terminate SIGTERM"), calls);
    }

    @Test
    void signalsBeforeAttachArePending() {
        var pid = kernel.spawn(Kernel.ROOT, spawn("prog"));
        kernel.start(pid);
        kernel.kill(pid, Signal.SIGSTOP);
        kernel.kill(pid, Signal.SIGTERM);
        kernel.kill(pid, Signal.SIGKILL);
        var runtime = new FakeRuntime(calls, pid);
        assertEquals(Signal.SIGKILL, kernel.attach(pid, runtime), "SIGKILL wins");
        assertEquals(List.of(pid + " stop"), calls, "a stop before attach applies at once");
        assertNull(kernel.attach(pid, runtime), "taken once");
    }

    @Test
    void terminateWithoutRunningCodeIsPending() {
        var pid = kernel.spawn(Kernel.ROOT, spawn("prog"));
        kernel.start(pid);
        var runtime = new FakeRuntime(calls, pid);
        kernel.attach(pid, runtime);
        runtime.running = false;
        kernel.kill(pid, Signal.SIGINT);
        assertEquals(Signal.SIGINT, kernel.attach(pid, runtime));
    }

    @Test
    void killGroupSignalsTheCallerLast() {
        var shell = run(Kernel.ROOT, session(3, "bash"));
        var a = run(shell, group("a"));
        var b = run(a, spawn("b"));
        var c = run(a, spawn("c"));
        assertTrue(kernel.killGroup(b, a, Signal.SIGTERM));
        assertEquals(List.of(a + " terminate SIGTERM", c + " terminate SIGTERM", b + " terminate SIGTERM"), calls);
        assertFalse(kernel.killGroup(Kernel.ROOT, 99, Signal.SIGTERM));
    }

    @Test
    void ctrlCAndCtrlZReachTheForegroundGroup() {
        var shell = run(Kernel.ROOT, session(7, "bash"));
        var command = run(shell, group("vi"));
        kernel.setForeground(7, command);

        assertFalse(kernel.routeInput(Kernel.TERMINATE_EVENT, new Object[]{ 7 }), "not before handleSignals()");
        assertEquals(List.of(), calls);

        kernel.handleSignals();
        assertTrue(kernel.routeInput(Kernel.TERMINATE_EVENT, new Object[]{ 7 }));
        assertTrue(kernel.routeInput(Kernel.SUSPEND_EVENT, new Object[]{ 7 }));
        assertTrue(kernel.routeInput(Kernel.TERMINATE_EVENT, new Object[]{ 0 }), "0: the visible console");
        assertFalse(kernel.routeInput(Kernel.TERMINATE_EVENT, new Object[]{ 5 }), "a TTY nobody controls");
        assertFalse(kernel.routeInput("timer", new Object[]{ 7 }));
        assertEquals(List.of(command + " terminate SIGINT", command + " stop", command + " terminate SIGINT"), calls);
    }

    @Test
    void tableUpdates() {
        var pid = kernel.spawn(Kernel.ROOT, new Kernel.Spawn(List.of("prog"), "/", false, null, false, null, true));
        assertTrue(kernel.lookup(pid).background());
        kernel.setCwd(pid, "/home");
        kernel.start(pid);
        kernel.setArgv(pid, List.of("prog", "-v"));
        kernel.setService(pid, "gps-host");
        kernel.setBackground(pid, false);
        var info = kernel.process(pid).info();
        assertEquals(new ProcessInfo(pid, 0, 0, 0, List.of("prog", "-v"), "/home", null, info.startTime(), "running",
            "gps-host"), info);
        assertFalse(kernel.process(pid).background());

        var child = kernel.spawn(pid, spawn("child"));
        assertFalse(kernel.lookup(child).background(), "inherited from the parent");
    }

    @Test
    void terminateEscalatesToSigkillAfterTheGracePeriod() {
        var listening = run(Kernel.ROOT, spawn("cleans-up"));
        var ignoring = run(Kernel.ROOT, spawn("ignores"));
        var stopped = run(Kernel.ROOT, spawn("stopped"));
        kernel.catchSignal(listening, Signal.SIGTERM, true);
        kernel.catchSignal(ignoring, Signal.SIGTERM, true);
        kernel.catchSignal(stopped, Signal.SIGTERM, true);
        kernel.kill(stopped, Signal.SIGSTOP);
        calls.clear();

        var grace = 2_000_000_000L;
        var before = System.nanoTime();
        assertTrue(kernel.terminate(listening, grace));
        assertTrue(kernel.terminate(ignoring, grace));
        assertTrue(kernel.terminate(stopped, grace));
        assertFalse(kernel.terminate(Kernel.ROOT, grace), "the root cannot be signalled");
        assertEquals(List.of(
            listening + " signal SIGTERM", ignoring + " signal SIGTERM",
            stopped + " signal SIGTERM", stopped + " resume"
        ), calls, "a stopped process is continued to run its listeners");

        calls.clear();
        kernel.killOverdue(before);
        assertEquals(List.of(), calls, "nothing before the deadline");

        kernel.exit(listening);
        kernel.killOverdue(System.nanoTime() + grace);
        assertEquals(List.of(ignoring + " terminate SIGKILL", stopped + " terminate SIGKILL"), calls,
            "only the processes still running get SIGKILL");

        calls.clear();
        kernel.killOverdue(System.nanoTime() + 2 * grace);
        assertEquals(List.of(), calls, "once");
    }

    @Test
    void forceKillClosesTheRuntime() {
        var pid = run(Kernel.ROOT, spawn("prog"));
        kernel.forceKill(pid);
        kernel.forceKill(Kernel.ROOT);
        assertEquals(List.of(pid + " close"), calls);
    }

    @Test
    void forceKillWithoutRunningCodeIsPending() {
        var pid = kernel.spawn(Kernel.ROOT, spawn("prog"));
        kernel.start(pid);
        var runtime = new FakeRuntime(calls, pid);
        kernel.attach(pid, runtime);
        runtime.running = false;
        kernel.forceKill(pid);
        assertEquals(Signal.SIGKILL, kernel.attach(pid, runtime), "not lost");
    }

    @Test
    void parentsLearnOfTheirChildren() {
        var parent = run(Kernel.ROOT, spawn("shell"));
        var parentRuntime = new FakeRuntime(calls, parent);
        kernel.attach(parent, parentRuntime);
        var child = run(parent, spawn("prog"));
        var watched = new ArrayList<String>();
        kernel.addWatcher(new Kernel.ProcessWatcher() {
            @Override
            public void exited(ProcessInfo process, int code, @Nullable Signal signal, int releasedTty) {
                watched.add(process.pid() + " " + code + " " + signal);
            }
        });

        kernel.kill(child, Signal.SIGSTOP);
        kernel.exited(child, 143, Signal.SIGTERM);
        assertEquals(List.of(Notice.CHILD, Notice.CHILD), parentRuntime.wakes);
        assertEquals(List.of(child + " 143 SIGTERM"), watched);
        var inbox = Nullability.assertNonNull(kernel.inbox(parent));
        assertEquals(new ChildStatus(child, ChildStatus.EXITED, 143, "SIGTERM"), inbox.takeExit(child));
        assertEquals(List.of(new ChildStatus(child, ChildStatus.STOPPED, 0, null)), kernel.reap(parent));
        assertEquals(List.of(), kernel.reap(parent), "taken");
        assertTrue(kernel.reap(Kernel.ROOT).isEmpty(), "not the grandparent's");
        assertNull(kernel.inbox(child), "gone with the child");
    }

    @Test
    void messages() {
        var pid = run(Kernel.ROOT, spawn("prog"));
        var runtime = new FakeRuntime(calls, pid);
        kernel.attach(pid, runtime);
        var value = new Text("hello");
        assertEquals(Kernel.Delivery.SENT, kernel.send(Kernel.ROOT, pid, value));
        assertEquals(List.of(Notice.MESSAGE), runtime.wakes);
        var inbox = Nullability.assertNonNull(kernel.inbox(pid));
        var message = Nullability.assertNonNull(inbox.poll());
        assertEquals(Kernel.ROOT, message.from());
        assertSame(value, message.data(), "shared, not copied");
        assertNull(inbox.poll());

        for (var i = 0; i < Inbox.MAX_MESSAGES; i++) assertEquals(Kernel.Delivery.SENT, kernel.send(Kernel.ROOT, pid, value));
        assertEquals(Kernel.Delivery.FULL, kernel.send(Kernel.ROOT, pid, value));
        assertEquals(Kernel.Delivery.NO_PROCESS, kernel.send(Kernel.ROOT, 99, value));
        kernel.exited(pid, 0, null);
        assertEquals(Kernel.Delivery.NO_PROCESS, kernel.send(Kernel.ROOT, pid, value));
    }

    @Test
    void createdButNeverStartedIsDiscarded() {
        var pid = kernel.spawn(Kernel.ROOT, session(5, "bash"));
        assertEquals(Integer.valueOf(pid), kernel.foreground(5), "the new session controls the TTY");
        assertEquals(-1, kernel.exit(pid));
        assertNull(kernel.lookup(pid));
        assertNull(kernel.foreground(5), "a discarded session gives the TTY up");
        assertTrue(kernel.acceptsInput(5, Kernel.ROOT));
    }

    @Test
    void exitingProcessesOnlyEnd() {
        var pid = kernel.spawn(Kernel.ROOT, spawn("prog"));
        kernel.start(pid);
        var runtime = new FakeRuntime(calls, pid);
        kernel.attach(pid, runtime);
        kernel.catchSignal(pid, Signal.SIGUSR1, true);
        kernel.kill(pid, Signal.SIGSTOP);
        runtime.running = false;
        kernel.kill(pid, Signal.SIGTERM);
        calls.clear();
        kernel.reap(Kernel.ROOT);

        // Its code ended (killed while stopped); it runs its exit listeners now.
        kernel.exiting(pid);
        assertEquals("running", Nullability.assertNonNull(kernel.process(pid)).info().state(), "not stopped any more");
        assertEquals(List.of(new ChildStatus(pid, ChildStatus.CONTINUED, 0, null)), kernel.reap(Kernel.ROOT), "waiters see it continue");
        assertNull(kernel.attach(pid, runtime), "the pending signal was dropped");
        calls.clear();

        kernel.kill(pid, Signal.SIGSTOP);
        kernel.kill(pid, Signal.SIGTSTP);
        kernel.kill(pid, Signal.SIGUSR1);
        kernel.kill(pid, Signal.SIGCONT);
        assertEquals(List.of(), calls, "no stop, no listeners");
        assertFalse(Nullability.assertNonNull(kernel.process(pid)).stopped());

        kernel.kill(pid, Signal.SIGINT);
        kernel.forceKill(pid);
        assertEquals(List.of(pid + " terminate SIGINT", pid + " close"), calls, "ending signals end the exit listeners");
        assertNull(kernel.attach(pid, runtime), "but are not kept pending");
    }

    @Test
    void signals() {
        assertEquals(Signal.SIGTERM, Signal.ofNumber(15));
        assertEquals(Signal.SIGTSTP, Signal.ofName("SIGTSTP"));
        assertNull(Signal.ofName("SIGWINCH"));
        assertNull(Signal.ofNumber(0));
        assertEquals(143, Signal.SIGTERM.exitCode());
        assertFalse(Signal.SIGKILL.catchable());
        assertFalse(Signal.SIGSTOP.catchable());
        assertTrue(Signal.SIGCONT.catchable());
    }

    @Test
    void a_process_controls_itself_and_its_descendants() {
        var shell = run(Kernel.ROOT, spawn("bash"));
        var child = run(shell, group("ls"));
        var grandchild = run(child, spawn("cat"));
        var other = run(Kernel.ROOT, spawn("other"));

        assertTrue(kernel.mayControl(Kernel.ROOT, grandchild), "the root controls everybody");
        assertTrue(kernel.mayControl(child, child), "a process controls itself");
        assertTrue(kernel.mayControl(shell, grandchild), "and its descendants");
        assertFalse(kernel.mayControl(child, shell), "not its parent");
        assertFalse(kernel.mayControl(other, child), "nor unrelated processes");
        assertTrue(kernel.mayControl(other, 999), "an unknown pid is nobody's");

        // A parent that ended still reaps its child (its supervisor runs on).
        kernel.exit(child);
        assertTrue(kernel.mayControl(child, grandchild));
        assertFalse(kernel.mayControl(shell, grandchild), "the chain ends at the ended parent");
    }

    @Test
    void only_the_session_sets_its_terminals_foreground() {
        var shell = run(Kernel.ROOT, session(3, "bash"));
        var job = run(shell, group("vi"));
        var stranger = run(Kernel.ROOT, session(4, "bash"));
        var strangerJob = run(stranger, group("top"));

        assertTrue(kernel.mayControlTty(shell, 3, job), "the shell hands its TTY to a job");
        assertTrue(kernel.mayControlTty(job, 3, shell), "and a member gives it back");
        assertFalse(kernel.mayControlTty(stranger, 3, strangerJob), "another session cannot take it");
        assertFalse(kernel.mayControlTty(shell, 3, strangerJob), "nor hand it to a group of another session");
        assertTrue(kernel.mayControlTty(Kernel.ROOT, 3, strangerJob));
        assertTrue(kernel.mayControlTty(stranger, 9, 1), "a TTY no session controls has nothing to protect");

        // Whoever started a session (an ancestor of its leader) sets it up.
        var launcher = run(Kernel.ROOT, spawn("login"));
        var leader = kernel.spawn(launcher, session(6, "bash"));
        assertTrue(kernel.mayControlTty(launcher, 6, leader));
        assertFalse(kernel.mayControlTty(stranger, 6, leader));
    }

    @Test
    void the_caller_comes_from_the_engine() {
        assertEquals(Kernel.ROOT, kernel.caller(), "without an engine the host is calling");
        kernel.setCaller(() -> 42);
        assertEquals(42, kernel.caller());
    }

    @Test
    void a_call_on_behalf_of_a_process_has_its_caller() throws Exception {
        kernel.setCaller(() -> 42);
        assertEquals(7, (int) kernel.callAs(7, () -> kernel.callAs(8, () -> 0) + kernel.caller()));
        assertEquals(42, kernel.caller(), "after the call");
        var other = new Kernel();
        assertEquals(Kernel.ROOT, (int) kernel.callAs(7, other::caller), "another computer's kernel");
    }
}
