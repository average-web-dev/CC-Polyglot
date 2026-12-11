// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleCraftCommand;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * The workbench peripheral allows you to craft items within the turtle's inventory.
 *
 * @cc.module workbench
 * @hidden
 * @cc.see turtle.craft This uses the {@link CraftingTablePeripheral} peripheral to craft items.
 */
public class CraftingTablePeripheral implements IPeripheral {
    private final ITurtleAccess turtle;

    public CraftingTablePeripheral(ITurtleAccess turtle) {
        this.turtle = turtle;
    }

    @Override
    public String getType() {
        return "workbench";
    }

    /**
     * Craft items using the recipe in the turtle's inventory.
     *
     * @param count The maximum number of crafts to perform; {@code 0} only checks that there is a recipe.
     * @return {@code true} once crafted.
     * @throws ScriptException If the count is out of range; with code {@code ERR_TURTLE_NO_RECIPE} if no recipe matches
     *                         the items in the inventory.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult craft(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return turtle.executeCommand(new TurtleCraftCommand(count.orElse(64)));
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other instanceof CraftingTablePeripheral;
    }

    @Override
    public Object getTarget() {
        return turtle;
    }
}
