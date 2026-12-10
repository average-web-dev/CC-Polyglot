// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.core.redstone.RedstoneAccess;

import java.util.List;

/**
 * Get and set redstone signals adjacent to this computer.
 * <p>
 * The {@link RedstoneAPI} library exposes three "types" of redstone control:
 * - Binary input/output ({@link #setOutput}/{@link #getInput}): These simply check if a redstone wire has any input or
 * output. A signal strength of 1 and 15 are treated the same.
 * - Analogue input/output ({@link #setAnalogOutput}/{@link #getAnalogInput}): These work with the actual signal
 * strength of the redstone wired, from 0 to 15.
 * - Bundled cables ({@link #setBundledOutput}/{@link #getBundledInput}): These interact with "bundled" cables, such
 * as those from Project:Red. These allow you to send 16 separate on/off signals. Each channel corresponds to a
 * dye, from white (0) to black (15): {@code redstone.setBundledOutput("back", { [Dye.RED]: true })}, with {@code Dye}
 * from the {@code color} module.
 * <p>
 * Whenever a redstone input changes, a [`event!redstone`] event will be fired. This may be used instead of repeativly
 * polling.
 * <p>
 * This module may also be referred to as {@code rs}. For example, one may call {@code rs.getSides()} instead of
 * {@link #getSides}.
 *
 * @cc.usage Toggle the redstone signal above the computer every 0.5 seconds.
 *
 * <pre>{@code
 * import redstone from 'redstone';
 *
 * setInterval(() => redstone.setOutput('top', !redstone.getOutput('top')), 500);
 * }</pre>
 * @cc.usage Mimic a redstone comparator in [subtraction mode][comparator].
 *
 * <pre>{@code
 * import rs from 'rs';
 *
 * // Check the inputs every tick.
 * setInterval(() => {
 *     const rear = rs.getAnalogInput('back');
 *     const sides = Math.max(rs.getAnalogInput('left'), rs.getAnalogInput('right'));
 *     rs.setAnalogOutput('front', Math.max(rear - sides, 0));
 * }, 50);
 * }</pre>
 * <p>
 * [comparator]: https://minecraft.wiki/w/Redstone_Comparator#Subtract_signal_strength "Redstone Comparator on
 * the Minecraft wiki."
 * @cc.module internal/redstone
 */
public class RedstoneAPI extends RedstoneMethods implements IComputerAPI {
    public RedstoneAPI(RedstoneAccess environment) {
        super(environment);
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/redstone" };
    }

    /**
     * Returns a table containing the six sides of the computer. Namely, "top", "bottom", "left", "right", "front" and
     * "back".
     *
     * @return A table of valid sides.
     * @cc.since 1.2
     * @cc-r.return ComputerSide[]
     */
    @ScriptFunction
    public final List<String> getSides() {
        return ComputerSide.NAMES;
    }
}
