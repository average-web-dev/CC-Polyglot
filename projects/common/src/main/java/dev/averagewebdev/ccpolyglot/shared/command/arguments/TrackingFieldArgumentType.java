// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.command.arguments;

import dev.averagewebdev.ccpolyglot.shared.command.Exceptions;
import dev.averagewebdev.ccpolyglot.shared.computer.metrics.basic.AggregatedMetric;

public final class TrackingFieldArgumentType extends ChoiceArgumentType<AggregatedMetric> {
    private static final TrackingFieldArgumentType INSTANCE = new TrackingFieldArgumentType();

    private TrackingFieldArgumentType() {
        super(
            AggregatedMetric.aggregatedMetrics().toList(),
            AggregatedMetric::name, AggregatedMetric::displayName, Exceptions.TRACKING_FIELD_ARG_NONE
        );
    }

    public static TrackingFieldArgumentType metric() {
        return INSTANCE;
    }
}
