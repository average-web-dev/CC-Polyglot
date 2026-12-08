// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.shared.computer.metrics;

import dev.averagewebdev.ccrhino.core.metrics.Metric;
import dev.averagewebdev.ccrhino.core.metrics.MetricsObserver;
import dev.averagewebdev.ccrhino.shared.computer.core.ServerComputer;

/**
 * A global version of {@link MetricsObserver}, which monitors multiple computers.
 */
public interface ComputerMetricsObserver {
    /**
     * Increment a computer's counter by 1.
     *
     * @param computer The computer which incremented its counter.
     * @param counter  The counter to observe.
     * @see MetricsObserver#observe(Metric.Counter)
     */
    void observe(ServerComputer computer, Metric.Counter counter);

    /**
     * Observe a single instance of an event.
     *
     * @param computer The computer which incremented its counter.
     * @param event    The event to observe.
     * @param value    The value corresponding to this event.
     * @see MetricsObserver#observe(Metric.Event, long)
     */
    void observe(ServerComputer computer, Metric.Event event, long value);
}
