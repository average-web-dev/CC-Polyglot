// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import com.mojang.serialization.Codec;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.detail.BlockReference;
import dev.averagewebdev.ccpolyglot.api.detail.DetailRegistry;
import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.api.filesystem.WritableMount;
import dev.averagewebdev.ccpolyglot.api.media.PrintoutContents;
import dev.averagewebdev.ccpolyglot.api.network.PacketNetwork;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElement;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredNode;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.redstone.BundledRedstoneProvider;
import dev.averagewebdev.ccpolyglot.api.scripting.GenericSource;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPIFactory;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleRefuelHandler;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.core.filesystem.WritableFileMount;
import dev.averagewebdev.ccpolyglot.impl.detail.DetailRegistryImpl;
import dev.averagewebdev.ccpolyglot.impl.network.wired.WiredNodeImpl;
import dev.averagewebdev.ccpolyglot.impl.upgrades.TurtleToolSpec;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ResourceMount;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext;
import dev.averagewebdev.ccpolyglot.shared.details.BlockDetails;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleTool;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.Function;

public abstract class AbstractCCPolyglotAPI implements CCPolyglotAPIService {
<<<<<<< HEAD
    private final DetailRegistry<ItemStack> itemStackDetails = new DetailRegistryImpl<>(ItemDetails::basic, stack -> ItemDetails.of(stack, true));
    private final DetailRegistry<BlockReference> blockDetails = new DetailRegistryImpl<>(BlockDetails::basic, BlockDetails::full);
    private final DetailRegistry<Entity> entityDetails = new DetailRegistryImpl<>(EntityDetails::basic, EntityDetails::full);
=======
    private final DetailRegistry<ItemStack> itemStackDetails = new DetailRegistryImpl<>(ItemDetails::fillBasic);
    private final DetailRegistry<BlockReference> blockDetails = new DetailRegistryImpl<>((m, r, b) -> BlockDetails.fillBasic(m, b));
    private final DetailRegistry<Entity> entityDetails = new DetailRegistryImpl<>((m, r, b) -> EntityDetails.fillBasic(m, b));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

    protected static final ResourceKey<Registry<UpgradeType<? extends ITurtleUpgrade>>> turtleUpgradeRegistryId = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_upgrade_type"));
    protected static final ResourceKey<Registry<UpgradeType<? extends IPocketUpgrade>>> pocketUpgradeRegistryId = ResourceKey.createRegistryKey(Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "pocket_upgrade_type"));

    public static @Nullable InputStream getResourceFile(MinecraftServer server, String domain, String subPath) {
        var manager = server.getResourceManager();
        var resource = manager.getResource(Identifier.fromNamespaceAndPath(domain, subPath)).orElse(null);
        if (resource == null) return null;
        try {
            return resource.open();
        } catch (IOException ignored) {
            return null;
        }
    }

    @Override
    public final int createUniqueNumberedSaveDir(MinecraftServer server, String parentSubPath) {
        return ServerContext.get(server).getNextId(parentSubPath);
    }

    @Override
    public final WritableMount createSaveDirMount(MinecraftServer server, String subPath, long capacity) {
        var root = ServerContext.get(server).storageDir().toFile();
        return new WritableFileMount(new File(root, subPath), capacity);
    }

    @Override
    public final @Nullable Mount createResourceMount(MinecraftServer server, String domain, String subPath) {
        var mount = ResourceMount.get(domain, subPath, server.getResourceManager());
        return mount.exists("") ? mount : null;
    }

    @Override
    public final void registerGenericSource(Function<MinecraftServer, GenericSource> source) {
        GenericSources.register(source);
    }

    @Override
    public final void registerBundledRedstoneProvider(BundledRedstoneProvider provider) {
        BundledRedstone.register(provider);
    }

    @Override
    public final int getBundledRedstoneOutput(Level world, BlockPos pos, Direction side) {
        return BundledRedstone.getDefaultOutput(world, pos, side);
    }

    @Override
    public final PacketNetwork getWirelessNetwork(MinecraftServer server) {
        return ServerContext.get(server).wirelessNetwork();
    }

    @Override
    public final void registerAPIFactory(IComputerAPIFactory factory) {
        ApiFactories.register(factory);
    }

    @Override
    public final WiredNode createWiredNodeForElement(WiredElement element) {
        return new WiredNodeImpl(element);
    }

    @Override
    public final void registerRefuelHandler(TurtleRefuelHandler handler) {
        TurtleRefuelHandlers.register(handler);
    }

    @Override
    public final ResourceKey<Registry<UpgradeType<? extends ITurtleUpgrade>>> turtleUpgradeRegistryId() {
        return turtleUpgradeRegistryId;
    }

    @Override
    public Codec<ITurtleUpgrade> turtleUpgradeCodec() {
        return TurtleUpgrades.instance().upgradeCodec();
    }

    @Override
    public ITurtleUpgrade createTurtleTool(TurtleToolSpec spec) {
        return new TurtleTool(spec);
    }

    @Override
    public final ResourceKey<Registry<UpgradeType<? extends IPocketUpgrade>>> pocketUpgradeRegistryId() {
        return pocketUpgradeRegistryId;
    }

    @Override
    public Codec<IPocketUpgrade> pocketUpgradeCodec() {
        return PocketUpgrades.instance().upgradeCodec();
    }

    @Override
    public final DetailRegistry<ItemStack> getItemStackDetailRegistry() {
        return itemStackDetails;
    }

    @Override
    public final DetailRegistry<BlockReference> getBlockInWorldDetailRegistry() {
        return blockDetails;
    }

    @Override
    public DetailRegistry<Entity> getEntityDetailRegistry() {
        return entityDetails;
    }

    @Override
    public @Nullable PrintoutContents getPrintoutContents(ItemStack stack) {
        return stack.get(ModRegistry.DataComponents.PRINTOUT.get());
    }
}
