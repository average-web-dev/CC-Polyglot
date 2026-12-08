// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl;

import com.mojang.serialization.Codec;
import dev.averagewebdev.ccrhino.api.CCRhinoAPI;
import dev.averagewebdev.ccrhino.api.detail.BlockReference;
import dev.averagewebdev.ccrhino.api.detail.DetailRegistry;
import dev.averagewebdev.ccrhino.api.filesystem.Mount;
import dev.averagewebdev.ccrhino.api.filesystem.WritableMount;
import dev.averagewebdev.ccrhino.api.scripting.GenericSource;
import dev.averagewebdev.ccrhino.api.scripting.IComputerAPIFactory;
import dev.averagewebdev.ccrhino.api.media.MediaProvider;
import dev.averagewebdev.ccrhino.api.media.PrintoutContents;
import dev.averagewebdev.ccrhino.api.network.PacketNetwork;
import dev.averagewebdev.ccrhino.api.network.wired.WiredElement;
import dev.averagewebdev.ccrhino.api.network.wired.WiredNode;
import dev.averagewebdev.ccrhino.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccrhino.api.redstone.BundledRedstoneProvider;
import dev.averagewebdev.ccrhino.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccrhino.api.turtle.TurtleRefuelHandler;
import dev.averagewebdev.ccrhino.api.upgrades.UpgradeType;
import dev.averagewebdev.ccrhino.impl.upgrades.TurtleToolSpec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * Backing interface for {@link CCRhinoAPI}
 * <p>
 * Do <strong>NOT</strong> directly reference this class. It exists for internal use by the API.
 */
@ApiStatus.Internal
public interface CCRhinoAPIService {
    static CCRhinoAPIService get() {
        var instance = Instance.INSTANCE;
        return instance == null ? Services.raise(CCRhinoAPIService.class, Instance.ERROR) : instance;
    }

    String getInstalledVersion();

    int createUniqueNumberedSaveDir(MinecraftServer server, String parentSubPath);

    WritableMount createSaveDirMount(MinecraftServer server, String subPath, long capacity);

    @Nullable
    Mount createResourceMount(MinecraftServer server, String domain, String subPath);

    void registerGenericSource(GenericSource source);

    void registerBundledRedstoneProvider(BundledRedstoneProvider provider);

    int getBundledRedstoneOutput(Level world, BlockPos pos, Direction side);

    void registerMediaProvider(MediaProvider provider);

    PacketNetwork getWirelessNetwork(MinecraftServer server);

    void registerAPIFactory(IComputerAPIFactory factory);

    WiredNode createWiredNodeForElement(WiredElement element);

    void registerRefuelHandler(TurtleRefuelHandler handler);

    ResourceKey<Registry<UpgradeType<? extends ITurtleUpgrade>>> turtleUpgradeRegistryId();

    Codec<ITurtleUpgrade> turtleUpgradeCodec();

    ResourceKey<Registry<UpgradeType<? extends IPocketUpgrade>>> pocketUpgradeRegistryId();

    ITurtleUpgrade createTurtleTool(TurtleToolSpec spec);

    Codec<IPocketUpgrade> pocketUpgradeCodec();

    DetailRegistry<ItemStack> getItemStackDetailRegistry();

    DetailRegistry<BlockReference> getBlockInWorldDetailRegistry();

    DetailRegistry<Entity> getEntityDetailRegistry();

    @Nullable
    PrintoutContents getPrintoutContents(ItemStack stack);

    final class Instance {
        static final @Nullable CCRhinoAPIService INSTANCE;
        static final @Nullable Throwable ERROR;

        static {
            var helper = Services.tryLoad(CCRhinoAPIService.class);
            INSTANCE = helper.instance();
            ERROR = helper.error();
        }

        private Instance() {
        }
    }
}
