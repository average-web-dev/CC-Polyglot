// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The action keys of a pocket computer ("Pocket Action 1" … "4"): which process holds each, under which label.
 * <p>
 * Each action has at most one normal holder and one fallback holder. The normal one is active while it is there; the
 * fallback holds the action meanwhile and is active again once the normal one is gone. Registrations end with their
 * process or with the kernel (a reboot), and are not saved.
 */
public final class PocketActions {
    /** The number of action keys. */
    public static final int COUNT = 4;
    /** The translation key of the category of the action keys in the game's controls. */
    public static final String KEY_CATEGORY = "key.categories.cc_polyglot";

    private final Holder[] normal = new Holder[COUNT];
    private final Holder[] fallback = new Holder[COUNT];
    private @Nullable Kernel watched;

    /**
     * A registration.
     *
     * @param action   The action, from 1 to 4.
     * @param label    What the action does, for the player.
     * @param fallback Whether it gives way to a normal registration.
     * @param pid      The process holding it.
     * @param active   Whether a key press goes to it now (a fallback is not while a normal registration is there).
     * @cc-r.interface
     */
    public record PocketActionRegistration(int action, String label, boolean fallback, int pid, boolean active) {
    }

    private record Holder(int pid, String label) {
    }

    /**
     * The translation key of an action key's name ("Pocket Action 1").
     *
     * @param action The action, from 1 to {@link #COUNT}.
     * @return Its translation key.
     */
    public static String keyName(int action) {
        return "key.cc_polyglot.pocket_action_" + action;
    }

    /**
     * Ends the registrations of the processes of {@code kernel} with them, and all of them when it closes.
     *
     * @param kernel The computer's kernel now.
     */
    public synchronized void watch(Kernel kernel) {
        if (kernel == watched) return;
        watched = kernel;
        kernel.addWatcher(new Kernel.ProcessWatcher() {
            @Override
            public void ended(int pid) {
                PocketActions.this.ended(pid);
            }

            @Override
            public void closed() {
                kernel.removeWatcher(this);
                synchronized (PocketActions.this) {
                    if (watched == kernel) {
                        watched = null;
                        clear();
                    }
                }
            }
        });
    }

    /**
     * Register {@code pid} for an action. A process registering again changes its label or kind.
     *
     * @param pid        The process.
     * @param action     The action, from 1 to {@link #COUNT}.
     * @param label      What it does.
     * @param isFallback Whether it gives way to a normal registration.
     * @throws ScriptException {@code EBUSY} if another process holds the action the same way.
     */
    public synchronized void register(int pid, int action, String label, boolean isFallback) throws ScriptException {
        var index = action - 1;
        var mine = isFallback ? fallback : normal;
        var other = isFallback ? normal : fallback;
        var holder = mine[index];
        if (holder != null && holder.pid() != pid) {
            throw error("EBUSY", "resource busy or locked, action " + action + " is held by process " + holder.pid());
        }
        mine[index] = new Holder(pid, label);
        var previous = other[index];
        if (previous != null && previous.pid() == pid) other[index] = null;
    }

    /**
     * Give up an action.
     *
     * @param pid    The process.
     * @param action The action, from 1 to {@link #COUNT}.
     * @return Whether {@code pid} held it.
     * @throws ScriptException {@code EPERM} if only another process holds it.
     */
    public synchronized boolean unregister(int pid, int action) throws ScriptException {
        var index = action - 1;
        var removed = false;
        for (var holders : List.of(normal, fallback)) {
            var holder = holders[index];
            if (holder != null && holder.pid() == pid) {
                holders[index] = null;
                removed = true;
            }
        }
        if (removed || (normal[index] == null && fallback[index] == null)) return removed;
        throw error("EPERM", "operation not permitted, action " + action + " is held by another process");
    }

    /**
     * Every registration, by action, the active one first.
     *
     * @return The registrations.
     */
    public synchronized List<PocketActionRegistration> list() {
        var list = new ArrayList<PocketActionRegistration>();
        for (var i = 0; i < COUNT; i++) {
            var main = normal[i];
            var back = fallback[i];
            if (main != null) list.add(new PocketActionRegistration(i + 1, main.label(), false, main.pid(), true));
            if (back != null) list.add(new PocketActionRegistration(i + 1, back.label(), true, back.pid(), main == null));
        }
        return list;
    }

    /**
     * The registration a press of the action's key goes to.
     *
     * @param action The action, from 1 to {@link #COUNT}.
     * @return The active registration, or {@code null} if nobody holds the action.
     */
    public synchronized @Nullable PocketActionRegistration active(int action) {
        if (action < 1 || action > COUNT) return null;
        var main = normal[action - 1];
        if (main != null) return new PocketActionRegistration(action, main.label(), false, main.pid(), true);
        var back = fallback[action - 1];
        return back == null ? null : new PocketActionRegistration(action, back.label(), true, back.pid(), true);
    }

    /**
     * {@code pid} ended: its registrations end with it.
     *
     * @param pid The process.
     */
    public synchronized void ended(int pid) {
        for (var i = 0; i < COUNT; i++) {
            if (normal[i] != null && normal[i].pid() == pid) normal[i] = null;
            if (fallback[i] != null && fallback[i].pid() == pid) fallback[i] = null;
        }
    }

    /** Drops every registration. */
    public synchronized void clear() {
        for (var i = 0; i < COUNT; i++) {
            normal[i] = null;
            fallback[i] = null;
        }
    }

    private static ScriptException error(String code, String message) {
        return ScriptError.of(
            code.equals("EPERM") ? ScriptError.Kind.PERMISSION : ScriptError.Kind.STATE, code, code + ": " + message
        ).exception();
    }
}
