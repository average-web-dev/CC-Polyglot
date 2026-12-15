// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.crafting.TurtleGridCommand;

import java.util.Optional;

/**
 * What only CraftOS needs of a turtle (#97 P3, Q12): CC's workbench crafted from the turtle's inventory, which ours does
 * not. CraftOS shows it as the {@code workbench} on a side while the crafting upgrade is fitted.
 *
 * @cc.module internal/craftos_turtle
 * @hidden
 */
public class CraftOSTurtleAPI implements IComputerAPI {
    private final TurtleAccessInternal turtle;

    public CraftOSTurtleAPI(TurtleAccessInternal turtle) {
        this.turtle = turtle;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/craftos_turtle" };
    }

    /**
     * Craft from the inventory as CC's workbench did: the recipe lies in a 3 × 3 window of the inventory, with nothing
     * outside it.
     *
     * @param limit The most crafts, else 64; {@code 0} only checks that a recipe matches.
     * @return {@code true} once crafted.
     * @throws ScriptException With code {@code ERR_TURTLE_NO_CRAFTING} without the crafting upgrade,
     *                         {@code ERR_TURTLE_NO_RECIPE} if no recipe matches.
     * @cc-r.return boolean
     */
    @ScriptFunction
    public final MethodResult craft(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> limit) throws ScriptException {
        return turtle.executeCommand(TurtleGridCommand.craftInventory(limit.orElse(64)));
    }
}
