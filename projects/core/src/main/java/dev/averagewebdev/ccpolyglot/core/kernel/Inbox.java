// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * What waits for one process ({@link KernelProcess#inbox()}): the state changes of its children it has not reaped yet,
 * and the messages it has not received yet. Its lock is a leaf: nothing else is locked while it is held, so a runtime
 * may look into it under a lock of its own (the kernel's lock comes before a runtime's).
 */
public final class Inbox {
    /** How many child statuses wait at most; the oldest is dropped. */
    public static final int MAX_STATUSES = 256;
    /** How many messages wait at most; a send beyond that fails with {@code EAGAIN}. */
    public static final int MAX_MESSAGES = 256;

    private final ArrayDeque<ChildStatus> statuses = new ArrayDeque<>();
    private final ArrayDeque<Message> messages = new ArrayDeque<>();

    synchronized void addStatus(ChildStatus status) {
        if (statuses.size() >= MAX_STATUSES) statuses.poll();
        statuses.add(status);
    }

    /** Take every status that waits (oldest first); empty if none. */
    public synchronized List<ChildStatus> takeStatuses() {
        if (statuses.isEmpty()) return List.of();
        var taken = new ArrayList<>(statuses);
        statuses.clear();
        return taken;
    }

    /** Take the status of {@code child}'s end, if it waits. */
    public synchronized @Nullable ChildStatus takeExit(int child) {
        for (var it = statuses.iterator(); it.hasNext(); ) {
            var status = it.next();
            if (status.pid() == child && status.exited()) {
                it.remove();
                return status;
            }
        }
        return null;
    }

    synchronized boolean offer(Message message) {
        if (messages.size() >= MAX_MESSAGES) return false;
        messages.add(message);
        return true;
    }

    /** Take the oldest message, or {@code null}. */
    public synchronized @Nullable Message poll() {
        return messages.poll();
    }
}
