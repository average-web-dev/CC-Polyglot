// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.peripheral.commandblock;

import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.shared.computer.apis.CommandAPI;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * This peripheral allows you to interact with command blocks.
 * <p>
 * Command blocks are only wrapped as peripherals if the {@code enable_command_block} option is true within the
 * config.
 * <p>
 * This API is <em>not</em> the same as the {@link CommandAPI} API, which is exposed on command computers.
 *
 * @cc.module command
 */
public class CommandBlockPeripheral implements IPeripheral {
    /** The command did not succeed. */
    public static final String COMMAND_FAILED = "ERR_COMMAND_FAILED";

    private final CommandBlockEntity commandBlock;

    public CommandBlockPeripheral(CommandBlockEntity commandBlock) {
        this.commandBlock = commandBlock;
    }

    @Override
    public String getType() {
        return "command";
    }

    /**
     * Get the command this command block will run.
     *
     * @return The current command.
     */
    @ScriptFunction(mainThread = true)
    public final String getCommand() {
        return commandBlock.getCommandBlock().getCommand();
    }

    /**
     * Set the command block's command.
     *
     * @param command The new command.
     */
    @ScriptFunction(mainThread = true)
    public final void setCommand(String command) {
        commandBlock.getCommandBlock().setCommand(command);
        commandBlock.getCommandBlock().onUpdated((ServerLevel) commandBlock.getLevel());
    }

    /**
     * Execute the command block once.
     *
     * @return {@code true} once the command succeeded.
     * @throws ScriptException {@code ERR_COMMAND_FAILED} if the command failed.
     */
<<<<<<< HEAD
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> runCommand() throws ScriptException {
        commandBlock.getCommandBlock().performCommand(commandBlock.getLevel());
=======
    @LuaFunction(mainThread = true)
    public final Object[] runCommand() {
        commandBlock.getCommandBlock().performCommand((ServerLevel) commandBlock.getLevel());
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        var result = commandBlock.getCommandBlock().getSuccessCount();
        if (result <= 0) throw ScriptError.state(COMMAND_FAILED, "Command failed").exception();
        return Outcome.done(true);
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        return other != null && other.getClass() == getClass();
    }

    @Override
    public Object getTarget() {
        return commandBlock;
    }
}
