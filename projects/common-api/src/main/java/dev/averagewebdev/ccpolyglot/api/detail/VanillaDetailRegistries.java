// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.detail;

import dev.averagewebdev.ccpolyglot.impl.CCPolyglotAPIService;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * {@link DetailRegistry}s for built-in Minecraft types.
 */
public class VanillaDetailRegistries {
    /**
     * Provides details for {@link ItemStack}s.
     * <p>
     * This instance's {@link DetailRegistry#getBasicDetails(HolderLookup.Provider, Object)} is thread safe (assuming
     * the stack is immutable) and may be called from the computer thread.
     * <p>
     * This does not have special handling for {@linkplain ItemStack#isEmpty() empty item stacks}, and so the returned
     * details will be an empty stack of air. Callers should generally check for empty stacks before calling this.
     */
    public static final DetailRegistry<ItemStack> ITEM_STACK = CCPolyglotAPIService.get().getItemStackDetailRegistry();

    /**
     * Provides details for {@link BlockReference}, a reference to a {@link Block} in the world.
     * <p>
     * This instance's {@link DetailRegistry#getBasicDetails(HolderLookup.Provider, Object)} is thread safe and may be
     * called from the computer thread.
     */
    public static final DetailRegistry<BlockReference> BLOCK_IN_WORLD = CCPolyglotAPIService.get().getBlockInWorldDetailRegistry();

    /**
     * Provides details for {@link Entity}s.
     * <p>
     * This instance's {@link DetailRegistry#getBasicDetails(HolderLookup.Provider, Object)} is thread safe and may be
     * called from the computer thread.
     */
    public static final DetailRegistry<Entity> ENTITY = CCPolyglotAPIService.get().getEntityDetailRegistry();
}
