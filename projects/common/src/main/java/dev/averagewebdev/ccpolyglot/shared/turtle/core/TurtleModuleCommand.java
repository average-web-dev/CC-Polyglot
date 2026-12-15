// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import org.jspecify.annotations.Nullable;

/**
 * Plugging a module in from the selected inventory slot, or taking one out into it (#97).
 */
public final class TurtleModuleCommand {
    private TurtleModuleCommand() {
    }

    /**
     * Plug the selected slot's item in as a module; a module already in the slot comes out into the inventory.
     *
     * @param slot The module slot, or {@code null} for the first free one.
     * @return The command, whose result is the device name of the new module.
     */
    public static TurtleCommand equip(@Nullable Integer slot) {
        return access -> {
            var turtle = (TurtleAccessInternal) access;
            var modules = turtle.getModules();
            var inventory = turtle.getInventory();
            var selected = inventory.getItem(turtle.getSelectedSlot());
            if (selected.isEmpty()) return TurtleCommandResult.failure(TurtleErrorCodes.NOT_MODULE, "No item selected");

            var module = TurtleModules.moduleOf(turtle.getLevel().registryAccess(), selected);
            if (module == null) return TurtleCommandResult.failure(TurtleErrorCodes.NOT_MODULE, "Not a module");

            int target;
            if (slot != null) {
                if (slot >= modules.size()) return TurtleCommandResult.failure(TurtleErrorCodes.NO_SPACE, "No module slot " + slot);
                target = slot;
            } else {
                target = firstFree(modules);
                if (target < 0) return TurtleCommandResult.failure(TurtleErrorCodes.NO_SPACE, "No free module slot");
            }

            var old = modules.get(target);
            var oldItem = old == null ? null : old.item().copy();
            inventory.removeItem(turtle.getSelectedSlot(), 1);
            modules.set(target, module);
            if (oldItem != null) TurtleUtil.storeItemOrDrop(turtle, oldItem);
            turtle.playAnimation(TurtleAnimation.WAIT);

            var plugged = modules.get(target);
            return TurtleCommandResult.success(new Object[]{ plugged == null ? null : plugged.deviceId() });
        };
    }

    /**
     * Take the module with a device name out into the selected slot (or the next free one).
     *
     * @param name The device name.
     * @return The command, whose result is whether a module came out.
     */
    public static TurtleCommand unequip(String name) {
        return access -> {
            var module = ((TurtleAccessInternal) access).getModules().find(name);
            return module == null ? TurtleCommandResult.success(new Object[]{ false }) : unequip(access, module.slot());
        };
    }

    /**
     * Take the module in a slot out into the selected slot (or the next free one).
     *
     * @param slot The module slot.
     * @return The command, whose result is whether a module came out.
     */
    public static TurtleCommand unequip(int slot) {
        return access -> unequip(access, slot);
    }

    private static TurtleCommandResult unequip(ITurtleAccess access, int slot) {
        var modules = ((TurtleAccessInternal) access).getModules();
        var module = modules.get(slot);
        if (module == null) return TurtleCommandResult.success(new Object[]{ false });

        var item = module.item().copy();
        modules.set(slot, null);
        TurtleUtil.storeItemOrDrop(access, item);
        access.playAnimation(TurtleAnimation.WAIT);
        return TurtleCommandResult.success(new Object[]{ true });
    }

    private static int firstFree(TurtleModules modules) {
        for (var slot = 0; slot < modules.size(); slot++) {
            if (modules.get(slot) == null) return slot;
        }
        return -1;
    }
}
