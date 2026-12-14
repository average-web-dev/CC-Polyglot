// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeCarrier;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The upgrade hook {@code cctest:test} (#97): records what it was told, per carrier position, for the gametests.
 */
public final class TestUpgradeHook implements UpgradeHook {
    public static final String ID = "test";

    private static final Map<BlockPos, List<String>> events = new ConcurrentHashMap<>();
    private static final Map<BlockPos, Integer> updates = new ConcurrentHashMap<>();

    /**
     * What the hook was told at a position: {@code attached <slot>} and {@code detached <slot>}, in order.
     *
     * @param pos The carrier's position.
     * @return The events.
     */
    public static List<String> events(BlockPos pos) {
        return List.copyOf(events.getOrDefault(pos, List.of()));
    }

    /**
     * How often the hook was updated at a position.
     *
     * @param pos The carrier's position.
     * @return The number of updates.
     */
    public static int updates(BlockPos pos) {
        return updates.getOrDefault(pos, 0);
    }

    @Override
    public void attached(UpgradeCarrier carrier, int slot, ItemStack item) {
        events.computeIfAbsent(carrier.position().immutable(), k -> new CopyOnWriteArrayList<>()).add("attached " + slot);
    }

    @Override
    public void detached(UpgradeCarrier carrier, int slot, ItemStack item) {
        events.computeIfAbsent(carrier.position().immutable(), k -> new CopyOnWriteArrayList<>()).add("detached " + slot);
    }

    @Override
    public void update(UpgradeCarrier carrier, int slot, ItemStack item) {
        updates.merge(carrier.position().immutable(), 1, Integer::sum);
    }
}
