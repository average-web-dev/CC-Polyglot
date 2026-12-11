// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.metrics.basic;

import dev.averagewebdev.ccpolyglot.core.metrics.Metric;
import dev.averagewebdev.ccpolyglot.core.metrics.Metrics;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.stream.Stream;

/**
 * An aggregate of a specific metric.
 *
 * @param metric    The metric we're aggregating.
 * @param aggregate The aggregate to use.
 */
public record AggregatedMetric(Metric metric, Aggregate aggregate) {
    public static final String TRANSLATION_PREFIX = "tracking_field.cc_polyglot.";

    public static Stream<AggregatedMetric> aggregatedMetrics() {
        Metrics.init();
        return Metric.metrics().values().stream()
            .flatMap(m -> m instanceof Metric.Counter
                ? Stream.of(new AggregatedMetric(m, Aggregate.NONE))
                : Arrays.stream(Aggregate.values()).map(a -> new AggregatedMetric(m, a))
            );
    }

    public String name() {
        return aggregate() == Aggregate.NONE ? metric.name() : metric().name() + "_" + aggregate().id();
    }

    public Component displayName() {
        Component name = Component.translatable(TRANSLATION_PREFIX + metric().name() + ".name");
        return aggregate() == Aggregate.NONE ? name : Component.translatable(TRANSLATION_PREFIX + aggregate().id(), name);
    }
}
