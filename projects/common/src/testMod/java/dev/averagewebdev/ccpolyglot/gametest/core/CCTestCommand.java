// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import com.mojang.brigadier.CommandDispatcher;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.mixin.gametest.TestCommandAccessor;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import static dev.averagewebdev.ccpolyglot.core.util.Nullability.assertNonNull;
import static dev.averagewebdev.ccpolyglot.shared.command.builder.CommandBuilder.command;
import static dev.averagewebdev.ccpolyglot.shared.command.builder.HelpingArgumentBuilder.choice;
import static net.minecraft.commands.Commands.literal;

/**
 * Helper commands for importing/exporting the computer directory.
 */
class CCTestCommand {
    public static final LevelResource LOCATION = new LevelResource(CCPolyglotAPI.MOD_ID);

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext) {
        dispatcher.register(choice("cctest")
            .then(literal("import").executes(context -> {
                importFiles(context.getSource().getServer());
                return 0;
            }))
            .then(literal("export").executes(context -> {
                exportFiles(context.getSource().getServer());

                for (var function : GameTestRegistry.getAllTestFunctions()) {
                    TestCommandAccessor.callExportTestStructure(context.getSource(), function.structureName());
                }
                return 0;
            }))
            .then(literal("regen-structures").executes(context -> {
                for (var function : GameTestRegistry.getAllTestFunctions()) {
                    dispatcher.execute("test import " + function.structureName(), context.getSource());
                    TestCommandAccessor.callExportTestStructure(context.getSource(), function.structureName());
                }
                return 0;
            }))

            .then(literal("marker").executes(context -> {
                var player = context.getSource().getPlayerOrException();
                var pos = StructureUtils.findNearestStructureBlock(player.blockPosition(), 15, player.serverLevel()).orElse(null);
                if (pos == null) return error(context.getSource(), "No nearby test");

                var structureBlock = (StructureBlockEntity) player.level().getBlockEntity(pos);
                if (structureBlock == null) return error(context.getSource(), "No nearby structure block");
                var info = GameTestRegistry.getTestFunction(structureBlock.getMetaData());

                // Kill the existing armor stand
                player
                    .serverLevel().getEntities(EntityType.ARMOR_STAND, x -> x.isAlive() && x.getName().getString().equals(info.testName()))
                    .forEach(Entity::kill);

                // And create a new one
                var nbt = new CompoundTag();
                nbt.putBoolean("Marker", true);
                nbt.putBoolean("Invisible", true);
                var armorStand = assertNonNull(EntityType.ARMOR_STAND.create(player.level()));
                armorStand.readAdditionalSaveData(nbt);
                armorStand.copyPosition(player);
                armorStand.setCustomName(Component.literal(info.testName()));
                player.level().addFreshEntity(armorStand);
                return 0;
            }))

            .then(command("give-computer").arg("item", ItemArgument.item(buildContext)).executes(context -> {
                var item = context.getArgument("item", ItemInput.class);

                var player = context.getSource().getPlayerOrException();
                var pos = StructureUtils.findNearestStructureBlock(player.blockPosition(), 15, player.serverLevel()).orElse(null);
                if (pos == null) return error(context.getSource(), "No nearby test");

                var structureBlock = (StructureBlockEntity) player.level().getBlockEntity(pos);
                if (structureBlock == null) return error(context.getSource(), "No nearby structure block");
                var info = GameTestRegistry.getTestFunction(structureBlock.getMetaData());

                var stack = item.createItemStack(1, false);
                stack.set(ModRegistry.DataComponents.COMPUTER_ID.get(), new NonNegativeId(1));
                stack.set(DataComponents.CUSTOM_NAME, Component.literal(info.testName()));
                if (!player.getInventory().add(stack)) {
                    var itemEntity = player.drop(stack, false);
                    if (itemEntity != null) {
                        itemEntity.setNoPickUpDelay();
                        itemEntity.setThrower(player);
                    }
                }

                return 1;
            }))
        );
    }

    public static void importFiles(MinecraftServer server) {
        try {
            Copier.replicate(getSourceComputerPath(), getWorldComputerPath(server, 0));
            // The network tests use computers 2 to 28 (Net_Test 2 to 14, Craftos_Test.Network 15 to 19, Mixed_network 20
            // to 25, Mixed_repeater 26 to 28; 0 and 1 are the ordinary test computers).
            for (var id = 2; id <= LAST_NETWORK_COMPUTER; id++) {
                Copier.replicate(getSourceComputerPath(), getWorldComputerPath(server, id));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void exportFiles(MinecraftServer server) {
        try {
            Copier.replicate(getWorldComputerPath(server, 0), getSourceComputerPath());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static final int LAST_NETWORK_COMPUTER = 28;

    private static Path getWorldComputerPath(MinecraftServer server, int id) {
        return server.getWorldPath(LOCATION).resolve("computer").resolve(Integer.toString(id));
    }

    /**
     * The test computers' files: the programs compiled from {@code src/testMod/ts/computer/}. Exporting writes into
     * this build output, so changes made in-game must be carried over to the TypeScript sources by hand.
     *
     * @return The directory holding the compiled test programs.
     */
    private static Path getSourceComputerPath() {
        return TestHooks.getComputerSourceDir();
    }

    private static int error(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message).withStyle(ChatFormatting.RED));
        return 0;
    }
}
