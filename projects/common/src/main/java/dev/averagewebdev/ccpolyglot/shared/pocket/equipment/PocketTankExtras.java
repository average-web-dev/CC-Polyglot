// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import dev.averagewebdev.ccpolyglot.shared.equipment.FluidTargets;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketTarget;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;

import java.util.Optional;

/**
 * Pumping and pouring with an item with fluids equipped on a pocket computer (a tank), at the block the player
 * carrying it looks at, within their reach: as with a bucket in their hand, done by the player themself (their
 * protection and game mode apply). The pocket computer must be in the player's main hand or offhand. Amounts are in
 * millibuckets (mB): a bucket is 1000 mB.
 * <p>
 * A method that has nothing to move (an empty tank, no fluid at the target, nothing in reach, an entity in the way)
 * returns {@code 0}. A move the world refuses throws an error with a {@code code}: {@code ERR_POCKET_NO_SPACE} (the
 * receiving side is full or holds another fluid), {@code ERR_POCKET_PROTECTED}, {@code ERR_POCKET_OBSTRUCTED} (the
 * fluid cannot be placed there); without a player {@code ERR_POCKET_NO_PLAYER}, outside a hand
 * {@code ERR_POCKET_NOT_HELD}.
 *
 * @cc.module pocket_equipment.fluid_storage
 */
public final class PocketTankExtras {
    private static final FluidTargets.Codes CODES = new FluidTargets.Codes(PocketAPI.NO_SPACE, PocketAPI.OBSTRUCTED);

    private final EquippedItem item;
    private final PocketEquipmentCarrier carrier;

    public PocketTankExtras(EquippedItem item, PocketEquipmentCarrier carrier) {
        this.item = item;
        this.carrier = carrier;
    }

    /**
     * Pump fluid in from what the player looks at, as an empty bucket would: a tank or cauldron, or a source block
     * of the world (a whole bucket, 1000 mB, which needs room for 1000 mB).
     *
     * @param limit The most to pump, in millibuckets. Defaults to as much as possible.
     * @return The amount pumped, {@code 0} if there was nothing to pump.
     * @throws ScriptException If the tank has no room for the fluid, the block is protected, or the pocket computer is
     *                         not in a player's hand.
     */
    @ScriptFunction(mainThread = true)
    public int pump(Optional<Integer> limit) throws ScriptException {
        var max = FluidTargets.limit(limit);
        var player = PocketTarget.handHolder(carrier.pocket());
        if (max == 0) return 0;

        var hit = PocketTarget.bucketTarget(player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit == null) return 0;
        checkProtected(player, hit, "Cannot pump from protected block");
        return FluidTargets.pump(item.fluids(), max, level(player), hit.getBlockPos(), hit.getDirection(), player, CODES);
    }

    /**
     * Pour fluid out into what the player looks at, as a full bucket would: into a tank or cauldron, or as a source
     * block into the world (a whole bucket, 1000 mB: into the block looked at if it can be waterlogged, else in front
     * of its face; water evaporates in the Nether).
     *
     * @param limit The most to pour, in millibuckets. Defaults to as much as possible.
     * @param fluid Which fluid to pour (an id, {@code "minecraft:water"}); by default the first the tank holds.
     * @return The amount poured, {@code 0} if the tank holds none of it, or less than a bucket for the world.
     * @throws ScriptException If the receiving tank has no room, the block is protected, the fluid cannot be placed
     *                         there, or the pocket computer is not in a player's hand.
     */
    @ScriptFunction(mainThread = true)
    public int pour(Optional<Integer> limit, Optional<String> fluid) throws ScriptException {
        var tank = item.fluids();
        var wanted = FluidTargets.fluidOf(fluid);
        var max = FluidTargets.limit(limit);
        var player = PocketTarget.handHolder(carrier.pocket());
        if (FluidTargets.first(tank, wanted).isEmpty() || max == 0) return 0;

        var hit = PocketTarget.bucketTarget(player, ClipContext.Fluid.NONE);
        if (hit == null) return 0;
        checkProtected(player, hit, "Cannot pour into protected block");
        return FluidTargets.pour(tank, wanted, max, level(player), hit.getBlockPos(), hit.getDirection(), hit, player, CODES);
    }

    private static ServerLevel level(ServerPlayer player) {
        return player.serverLevel();
    }

    /** A bucket's checks: the player may change the block, and use an item at its face. */
    private static void checkProtected(ServerPlayer player, BlockHitResult hit, String message) throws ScriptException {
        var pos = hit.getBlockPos();
        var face = hit.getDirection();
        if (!player.level().mayInteract(player, pos) || !player.mayUseItemAt(pos.relative(face), face, new ItemStack(Items.BUCKET))) {
            throw ScriptError.state(PocketAPI.PROTECTED, message).exception();
        }
    }
}
