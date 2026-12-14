// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.api;

import dev.averagewebdev.ccpolyglot.gametest.core.TestAPI;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestSequence;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Assertion state of a computer.
 *
 * @see TestAPI For the script interface for this.
 * @see TestExtensionsKt#thenComputerOk(GameTestSequence, String, String)
 */
public class ComputerState {
    public static final String DONE = "DONE";

    protected static final Map<String, ComputerState> lookup = new ConcurrentHashMap<>();

    /**
     * The state of computers that shut down, by label, kept until the computer starts again or its test is run again:
     * a computer that fails and then turns off must still report its failure.
     */
    protected static final Map<String, ComputerState> shutDown = new ConcurrentHashMap<>();

    /**
     * The tests which have passed or failed. Their computers may still boot again (the chunk is unloaded and loaded
     * while later tests run), and must not run the test program a second time.
     */
    private static final Set<String> finishedTests = ConcurrentHashMap.newKeySet();

    // Written on the computer thread and read on the server thread.
    protected final Set<String> markers = ConcurrentHashMap.newKeySet();
    protected volatile @Nullable String error;

    public boolean isDone(String marker) {
        return markers.contains(marker);
    }

    public void check(String marker) {
        if (!markers.contains(marker)) throw new IllegalStateException("Not yet at " + marker);
        if (error != null) throw new GameTestAssertException(error);
    }

    /**
     * The state of a running computer, else of the last one with this label that shut down.
     *
     * @param label The computer's label.
     * @return The computer's state, if one with this label ran.
     */
    public static @Nullable ComputerState get(String label) {
        var state = lookup.get(label);
        return state != null ? state : shutDown.get(label);
    }

    /**
     * Whether the computer with this label has shut down (and not started again).
     *
     * @param label The computer's label.
     * @return Whether it has shut down.
     */
    public static boolean hasShutDown(String label) {
        return !lookup.containsKey(label) && shutDown.containsKey(label);
    }

    /**
     * Forget the computers of a test that shut down in an earlier run of it, so their results do not count for this run.
     *
     * @param test The test's name; its computers are labelled with it or with {@code <test>.<name>}.
     */
    public static void forgetShutDown(String test) {
        shutDown.keySet().removeIf(label -> label.equals(test) || label.startsWith(test + "."));
    }

    public static void setFinished(String test, boolean finished) {
        if (finished) {
            finishedTests.add(test);
        } else {
            finishedTests.remove(test);
        }
    }

    /**
     * Whether the test of a computer has finished.
     *
     * @param label The computer's label: the test's name.
     * @return Whether that test passed or failed already.
     */
    public static boolean isFinished(String label) {
        return finishedTests.contains(label);
    }
}
