// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleFuelHandler;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Registry of {@link TurtleFuelHandler}s. The first handler that takes an item burns it.
 */
public final class TurtleFuelHandlers {
    private static final List<TurtleFuelHandler> handlers = new CopyOnWriteArrayList<>();

    private TurtleFuelHandlers() {
    }

    public static synchronized void register(TurtleFuelHandler handler) {
        Objects.requireNonNull(handler, "handler cannot be null");
        handlers.add(handler);
    }

    /**
     * The handler that burns this item.
     *
     * @param turtle The turtle.
     * @param stack  The item.
     * @return Its handler, or {@code null} if it is no fuel.
     */
    public static @Nullable TurtleFuelHandler find(ITurtleAccess turtle, ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (var handler : handlers) {
            if (handler.isFuel(turtle, stack)) return handler;
        }
        return null;
    }

    public static boolean isFuel(ITurtleAccess turtle, ItemStack stack) {
        return find(turtle, stack) != null;
    }
}
