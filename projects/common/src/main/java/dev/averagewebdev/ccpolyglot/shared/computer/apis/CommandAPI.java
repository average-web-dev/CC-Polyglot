// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.computer.apis;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import dev.averagewebdev.ccpolyglot.api.component.AdminComputer;
import dev.averagewebdev.ccpolyglot.api.detail.BlockReference;
import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.Logging;
import dev.averagewebdev.ccpolyglot.shared.details.BlockDetails.BlockDetail;
import dev.averagewebdev.ccpolyglot.shared.details.BlockDetails;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails.EntityDetail;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails;
import dev.averagewebdev.ccpolyglot.shared.util.NBTUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
<<<<<<< HEAD
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.PlainTextContents;
=======
import net.minecraft.resources.Identifier;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

/**
 * @cc.module internal/commands
 * @cc.since 1.7
 */
public class CommandAPI implements IComputerAPI {
    private static final Logger LOG = LoggerFactory.getLogger(CommandAPI.class);

    private final IComputerSystem computer;
    private final AdminComputer admin;
    private final OutputReceiver receiver = new OutputReceiver();

    public CommandAPI(IComputerSystem computer, AdminComputer admin) {
        this.computer = computer;
        this.admin = admin;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/commands" };
    }

    /** The code of a command that ran and failed (D9): {@link #exec} throws it with the output attached. */
    public static final String ERR_COMMAND_FAILED = "ERR_COMMAND_FAILED";

    /** The code of a command that could not run at all because the server disabled command blocks. */
    public static final String ERR_COMMANDS_DISABLED = "ERR_COMMANDS_DISABLED";

    /** The {@code status} of a failed command, as the exit code of a failed program (Node's execSync error). */
    private static final int FAILED_STATUS = 1;

    /**
     * What a command printed, when it succeeded.
     *
     * @param stdout   The command's messages, one line each, every line ending with a newline.
     * @param stderr   The command's error messages, in the same form.
     * @param affected The number of "affected" objects (the definition varies from command to command).
     */
    public record CommandOutput(String stdout, String stderr, int affected) {
    }

<<<<<<< HEAD
    /**
     * A block position in the world.
     *
     * @param x The x coordinate.
     * @param y The y coordinate.
     * @param z The z coordinate.
     */
    public record BlockPosition(int x, int y, int z) {
    }

    private CommandOutput doCommand(String command) throws ScriptException {
        var server = computer.getLevel().getServer();
        if (!server.isCommandBlockEnabled()) {
            throw ScriptError.state(ERR_COMMANDS_DISABLED, "Command blocks are disabled by the server").exception();
        }

        var commandManager = server.getCommands();
        var state = new CommandState();
        receiver.clearOutput();
=======
    private Object[] doCommand(String command) {
        var level = computer.getLevel();
        if (!level.isCommandBlockEnabled()) {
            return new Object[]{ false, createOutput("Command blocks disabled by server") };
        }

        var commandManager = level.getServer().getCommands();
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        try {
            var source = getSource().withCallback((success, x) -> {
                if (success) state.successes++;
            });
            commandManager.performPrefixedCommand(source, command);
        } catch (Throwable t) {
            LOG.error(Logging.JAVA_ERROR, "Error running command.", t);
            receiver.stderr.append("Java Exception Thrown: ").append(t).append('\n');
            state.successes = 0;
        }

        var stdout = receiver.stdout.toString();
        var stderr = receiver.stderr.toString();
        if (state.successes > 0) return new CommandOutput(stdout, stderr, state.successes);

        var firstError = stderr.isEmpty() ? "" : ": " + stderr.lines().findFirst().orElse("");
        throw ScriptError.state(ERR_COMMAND_FAILED, "Command failed: " + command + firstError)
            .withField("command", new Text(command))
            .withField("stdout", new Text(stdout))
            .withField("stderr", new Text(stderr))
            .withField("status", new Int(FAILED_STATUS))
            .withField("affected", new Int(0))
            .exception();
    }

    private static final class CommandState {
        int successes;
    }

<<<<<<< HEAD
    private static Detail<BlockDetail> getBlockInfo(Level world, BlockPos pos) {
        // Get the details of the block
        var block = new BlockReference(world, pos);
        var table = BlockDetails.details(block);
=======
    private static Map<?, ?> getBlockInfo(ServerLevel world, BlockPos pos) {
        // Get the details of the block
        var block = new BlockReference(world, pos);
        var table = VanillaDetailRegistries.BLOCK_IN_WORLD.getDetails(world.registryAccess(), block);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        var tile = block.blockEntity();
        var nbt = tile == null ? null : NBTUtil.toScript(tile.saveWithFullMetadata(world.registryAccess()));
        if (nbt != null) table.put("nbt", nbt);

        return table;
    }

    /**
     * Execute a specific command and return what it printed.
     * <p>
     * Like Node's {@code child_process.execSync}, the command's messages come back as {@code stdout}, its error
     * messages as {@code stderr}.
     * <p>
     * A command that fails throws an error with the code {@code ERR_COMMAND_FAILED} and the fields {@code command},
     * {@code stdout}, {@code stderr}, {@code status} (1) and {@code affected}; {@code ERR_COMMANDS_DISABLED} when the server disabled
     * command blocks.
     *
     * @param command The command to execute.
     * @return The command's output and the number of objects it affected.
     * @throws ScriptException If the command failed or could not run.
     * @cc.usage Set the block above the command computer to stone.
     * <pre>{@code
     * commands.exec("setblock ~ ~1 ~ minecraft:stone")
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final CommandOutput exec(String command) throws ScriptException {
        return doCommand(command);
    }

    /**
     * List all available commands which the computer has permission to execute.
     *
     * @param path The sub-command to complete.
     * @return A list of all available commands
     */
    @ScriptFunction(mainThread = true)
    public final List<String> list(String... path) {
        var server = computer.getLevel().getServer();

        CommandNode<CommandSourceStack> node = server.getCommands().getDispatcher().getRoot();
        for (var name : path) {
            node = node.getChild(name);
            if (!(node instanceof LiteralCommandNode)) return List.of();
        }

        List<String> result = new ArrayList<>();
        for (CommandNode<?> child : node.getChildren()) {
            if (child instanceof LiteralCommandNode<?>) result.add(child.getName());
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Get the name of the dimension the current command computer is in, such as {@code minecraft:overworld}.
     *
     * @return The dimension the computer is in.
     * @see #getBlockPosition()
     * @since 1.119.0
     */
    @ScriptFunction
    public final String getDimension() {
        return computer.getLevel().dimension().identifier().toString();
    }

    /**
     * Get the position of the current command computer.
     *
     * @return The block's position.
     * @cc.see gps.locate To get the position of a non-command computer.
     * @see #getDimension()
     */
    @ScriptFunction
    public final BlockPosition getBlockPosition() {
        var pos = computer.getPosition();
        return new BlockPosition(pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * Get information about a range of blocks.
     * <p>
     * This returns the same information as [`getBlockInfo`], just for multiple
     * blocks at once.
     * <p>
     * Blocks are traversed by ascending y level, followed by z and x - the returned
     * list may be indexed using {@code x + z * width + y * width * depth} (counted from the start of the range).
     *
     * @param minX      The start x coordinate of the range to query.
     * @param minY      The start y coordinate of the range to query.
     * @param minZ      The start z coordinate of the range to query.
     * @param maxX      The end x coordinate of the range to query.
     * @param maxY      The end y coordinate of the range to query.
     * @param maxZ      The end z coordinate of the range to query.
     * @param dimension The dimension to query (e.g. "minecraft:overworld"). Defaults to the current dimension.
     * @return A list of information about each block.
     * @cc-r.return BlockInfo[]
     * @throws ScriptException If the coordinates are not within the world.
     * @throws ScriptException If trying to get information about more than 4096 blocks.
     * @cc.since 1.76
     * @cc.changed 1.99 Added {@code dimension} argument.
     * @cc.usage Print out all blocks in a cube around the computer.
     *
     * <pre>{@code
     * // Get a 3x3x3 cube around the computer
     * const { x, y, z } = commands.getBlockPosition();
     * const blocks = commands.getBlockInfos(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
     *
     * // Then loop over all blocks and print them out: y, then z, then x.
     * let i = 0;
     * for (let dy = -1; dy <= 1; dy++) {
     *     for (let dz = -1; dz <= 1; dz++) {
     *         for (let dx = -1; dx <= 1; dx++) {
     *             console.log(`${x + dx}, ${y + dy}, ${z + dz} => ${blocks[i++].name}`);
     *         }
     *     }
     * }
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final List<Detail<BlockDetail>> getBlockInfos(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Optional<String> dimension) throws ScriptException {
        // Get the details of the block
        var world = getLevel(dimension);
        var min = new BlockPos(
            Math.min(minX, maxX),
            Math.min(minY, maxY),
            Math.min(minZ, maxZ)
        );
        var max = new BlockPos(
            Math.max(minX, maxX),
            Math.max(minY, maxY),
            Math.max(minZ, maxZ)
        );
        if (!world.isInWorldBounds(min) || !world.isInWorldBounds(max)) {
            throw new ScriptException("Co-ordinates out of range");
        }

        var blocks = (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
        if (blocks > 4096) throw new ScriptException("Too many blocks");

        List<Detail<BlockDetail>> results = new ArrayList<>(blocks);
        for (var y = min.getY(); y <= max.getY(); y++) {
            for (var z = min.getZ(); z <= max.getZ(); z++) {
                for (var x = min.getX(); x <= max.getX(); x++) {
                    var pos = new BlockPos(x, y, z);
                    results.add(getBlockInfo(world, pos));
                }
            }
        }

        return results;
    }

    /**
     * Get some basic information about a block.
     * <p>
     * The returned object contains the same information as listed in [`block_details`]. If there is a block entity
     * for that block, its NBT will also be returned.
     *
     * @param x         The x position of the block to query.
     * @param y         The y position of the block to query.
     * @param z         The z position of the block to query.
     * @param dimension The dimension to query (e.g. "minecraft:overworld"). Defaults to the current dimension.
     * @return The given block's information.
     * @cc-r.return BlockInfo
     * @throws ScriptException If the coordinates are not within the world, or are not currently loaded.
     * @cc.changed 1.76 Added block state info to return value
     * @cc.changed 1.99 Added {@code dimension} argument.
     */
    @ScriptFunction(mainThread = true)
    public final Detail<BlockDetail> getBlockInfo(int x, int y, int z, Optional<String> dimension) throws ScriptException {
        var level = getLevel(dimension);
        var position = new BlockPos(x, y, z);
        if (!level.isInWorldBounds(position)) throw new ScriptException("Co-ordinates out of range");
        return getBlockInfo(level, position);
    }

    /**
     * Get all entities matching the given selector.
     *
     * @param selector An <a href="https://minecraft.wiki/w/Target_selectors">entity selector</a>, such as
     *                 <code>@p</code> or <code>@a</code>.
     * @return A list of information about all matching entities.
     * @throws ScriptException If the entity selector cannot be parsed.
     * @cc.since 1.118.0
     * @cc.usage Print the name of all entities within 10 blocks of the command computer.
     * <pre>{@code
     * for (const entity of commands.getEntities('@e[distance=..10]')) {
     *     console.log(entity.displayName);
     * }
     * }</pre>
     * @cc.see entity_details
     */
    @ScriptFunction(mainThread = true)
    public final List<Detail<EntityDetail>> getEntities(String selector) throws ScriptException {
        try {
            var reader = new StringReader(selector);
            var entitySelector = new EntitySelectorParser(reader, true).parse();
            if (reader.canRead()) throw new ScriptException("Invalid entity selector");

<<<<<<< HEAD
            return entitySelector.findEntities(getSource()).stream()
                .map(EntityDetails::details)
=======
            var source = getSource();
            var registries = source.getLevel().registryAccess();
            return entitySelector.findEntities(source).stream()
                .<Map<?, ?>>map(x -> VanillaDetailRegistries.ENTITY.getDetails(registries, x))
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
                .toList();
        } catch (CommandSyntaxException e) {
            throw new ScriptException("Invalid entity selector: " + e.getRawMessage().getString());
        }
    }

<<<<<<< HEAD
    private Level getLevel(Optional<String> id) throws ScriptException {
=======
    private ServerLevel getLevel(Optional<String> id) throws LuaException {
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        var currentLevel = computer.getLevel();

        if (id.isEmpty()) return currentLevel;

<<<<<<< HEAD
        var dimensionId = ResourceLocation.tryParse(id.get());
        if (dimensionId == null) throw new ScriptException("Invalid dimension name");

        Level level = currentLevel.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimensionId));
        if (level == null) throw new ScriptException("Unknown dimension");
=======
        var dimensionId = Identifier.tryParse(id.get());
        if (dimensionId == null) throw new LuaException("Invalid dimension name");

        var level = currentLevel.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, dimensionId));
        if (level == null) throw new LuaException("Unknown dimension");
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        return level;
    }

    private CommandSourceStack getSource() {
        var name = "@";
        var label = computer.getLabel();
        if (label != null) name = label;

        return new CommandSourceStack(receiver,
            Vec3.atCenterOf(computer.getPosition()), Vec2.ZERO,
            computer.getLevel(), admin.permissions(),
            name, Component.literal(name),
            computer.getLevel().getServer(), null
        );
    }

    /**
     * A {@link CommandSource} that collects a command's messages: those {@link CommandSourceStack#sendFailure} sends
     * (wrapped in an empty, red component) as stderr, the others as stdout.
     */
    private final class OutputReceiver implements CommandSource {
        private final StringBuilder stdout = new StringBuilder();
        private final StringBuilder stderr = new StringBuilder();

        void clearOutput() {
            stdout.setLength(0);
            stderr.setLength(0);
        }

        @Override
        public void sendSystemMessage(Component textComponent) {
            if (isFailure(textComponent)) {
                stderr.append(textComponent.getSiblings().getFirst().getString()).append('\n');
            } else {
                stdout.append(textComponent.getString()).append('\n');
            }
        }

        private static boolean isFailure(Component component) {
            return component.getContents() == PlainTextContents.EMPTY && component.getSiblings().size() == 1
                && Objects.equals(component.getStyle().getColor(), TextColor.fromLegacyFormat(ChatFormatting.RED));
        }

        @Override
        public boolean acceptsSuccess() {
            return true;
        }

        @Override
        public boolean acceptsFailure() {
            return true;
        }

        @Override
        public boolean shouldInformAdmins() {
            return computer.getLevel().getGameRules().get(GameRules.COMMAND_BLOCK_OUTPUT);
        }
    }
}
