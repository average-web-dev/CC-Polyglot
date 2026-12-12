// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import com.mojang.authlib.GameProfile;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.util.DirectionUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.UUID;

public final class TurtlePlayer {
    private static final Logger LOGGER = LoggerFactory.getLogger(TurtlePlayer.class);

    private static final GameProfile DEFAULT_PROFILE = new GameProfile(
        UUID.fromString("008bb3b8-9763-4afe-bfd8-6b3d906bf160"),
        "[CC-Polyglot]"
    );

    /**
     * The maximum distance this player can reach.
     */
    private static final double MAX_REACH = 2;

    private final ServerPlayer player;

    private TurtlePlayer(ServerPlayer player) {
        this.player = player;
    }

    private static TurtlePlayer create(ITurtleAccess turtle) {
        var world = (ServerLevel) turtle.getLevel();
        var profile = turtle.getOwningPlayer();

        var player = new TurtlePlayer(PlatformHelper.get().createFakePlayer(world, getProfile(profile)));
        player.setState(turtle);
        return player;
    }

    private static GameProfile getProfile(@Nullable GameProfile profile) {
        return profile != null ? profile : DEFAULT_PROFILE;
    }

    public static TurtlePlayer get(ITurtleAccess access) {
        if (!(access instanceof TurtleBrain brain)) throw new IllegalStateException("ITurtleAccess is not a brain");

        var player = brain.cachedPlayer;
        if (player == null || player.player.getGameProfile() != getProfile(access.getOwningPlayer())
            || player.player.level() != access.getLevel()) {
            player = brain.cachedPlayer = create(brain);
        } else {
            player.setState(access);
        }

        return player;
    }

    public static TurtlePlayer getWithPosition(ITurtleAccess turtle, BlockPos position, Direction direction) {
        var turtlePlayer = get(turtle);
        turtlePlayer.setPosition(turtle, position, direction);
        return turtlePlayer;
    }

    public ServerPlayer player() {
        return player;
    }

    private void setRotation(float y, float x) {
        player.setYRot(y);
        player.setXRot(x);
    }

    /**
     * Look along {@code direction} (any non-zero vector), as a player would: the yaw and pitch of that direction. Looking
     * straight up or down keeps the current yaw.
     *
     * @param direction The direction to look in.
     */
    public void look(Vec3 direction) {
        var horizontal = Math.sqrt(direction.x * direction.x + direction.z * direction.z);
        var yaw = horizontal == 0 ? player.getYRot() : (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
        setRotation(yaw, (float) Math.toDegrees(Math.atan2(-direction.y, horizontal)));
        player.xRotO = player.getXRot();
        player.yHeadRotO = player.yHeadRot = player.yRotO = player.getYRot();
    }

    private void setState(ITurtleAccess turtle) {
        if (player.containerMenu != player.inventoryMenu) {
            LOGGER.warn("Turtle has open container ({})", player.containerMenu);
            player.doCloseContainer();
        }

        var position = turtle.getPosition();
        player.setPosRaw(position.getX() + 0.5, position.getY() + 0.5, position.getZ() + 0.5);
        setRotation(turtle.getDirection().toYRot(), 0);

        player.getInventory().clearContent();

        // Prevent the turtle reaching too far.
        trySetAttribute(Attributes.BLOCK_INTERACTION_RANGE, MAX_REACH);
        trySetAttribute(Attributes.ENTITY_INTERACTION_RANGE, MAX_REACH);
    }

    private void trySetAttribute(Holder<Attribute> attribute, double value) {
        var instance = player.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    public void setPosition(ITurtleAccess turtle, BlockPos position, Direction direction) {
        var posX = position.getX() + 0.5;
        var posY = position.getY() + 0.5;
        var posZ = position.getZ() + 0.5;

        // Stop intersection with the turtle itself
        if (turtle.getPosition().equals(position)) {
            posX += 0.48 * direction.getStepX();
            posY += 0.48 * direction.getStepY();
            posZ += 0.48 * direction.getStepZ();
        }

        if (direction.getAxis() != Direction.Axis.Y) {
            setRotation(direction.toYRot(), 0);
        } else {
            setRotation(turtle.getDirection().toYRot(), DirectionUtil.toPitchAngle(direction));
        }

        player.setPosRaw(posX, posY, posZ);
        player.xo = posX;
        player.yo = posY;
        player.zo = posZ;
        player.xRotO = player.getXRot();
        player.yHeadRotO = player.yHeadRot = player.yRotO = player.getYRot();
    }

    public void loadInventory(ItemStack stack) {
        player.getInventory().clearContent();
        player.getInventory().setSelectedSlot(0);
        player.getInventory().setItem(0, stack);
    }

    public void loadInventory(ITurtleAccess turtle) {
        var inventory = player.getInventory();
        var turtleInventory = turtle.getInventory();
        var currentSlot = turtle.getSelectedSlot();
        var slots = turtleInventory.getContainerSize();

        // Load up the fake inventory
        inventory.setSelectedSlot(0);
        inventory.clearContent();
        for (var i = 0; i < slots; i++) {
            inventory.setItem(i, turtleInventory.getItem((currentSlot + i) % slots));
        }
    }

    public void unloadInventory(ITurtleAccess turtle) {
        unloadInventory(turtle, false);
    }

    /**
     * Put the fake player's inventory back into the turtle.
     *
     * @param turtle    The turtle.
     * @param keepUsing Keep an item in use: the same stacks go back into the turtle, so loading the inventory again on
     *                  the next tick continues the use.
     */
    public void unloadInventory(ITurtleAccess turtle, boolean keepUsing) {
        if (!keepUsing && player.isUsingItem()) player.stopUsingItem();

        var inventory = player.getInventory();
        var turtleInventory = turtle.getInventory();
        var currentSlot = turtle.getSelectedSlot();
        var slots = turtleInventory.getContainerSize();

        // Load up the fake inventory
        inventory.setSelectedSlot(0);
        for (var i = 0; i < slots; i++) {
            turtleInventory.setItem((currentSlot + i) % slots, inventory.getItem(i));
        }

        // Store (or drop) anything else we found
        var totalSize = inventory.getContainerSize();
        for (var i = slots; i < totalSize; i++) {
            TurtleUtil.storeItemOrDrop(turtle, inventory.getItem(i));
        }

        inventory.clearContent();
        turtleInventory.setChanged();
    }

    /**
     * Apply the attribute modifiers of the held item and its enchantments (a sword's attack damage, Efficiency's mining
     * speed), as a ticked player would have them.
     *
     * @return An action that removes them again.
     */
    public Runnable holdModifiers() {
        record Added(AttributeInstance instance, ResourceLocation id) {
        }
        var added = new ArrayList<Added>();
        player.getMainHandItem().forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            var instance = player.getAttribute(attribute);
            if (instance == null || instance.hasModifier(modifier.id())) return;
            instance.addTransientModifier(modifier);
            added.add(new Added(instance, modifier.id()));
        });
        return () -> added.forEach(x -> x.instance().removeModifier(x.id()));
    }

    /**
     * How much of a block the held item breaks per tick, as a player standing on the ground would (without Haste, which
     * a turtle cannot have), see {@link BlockState#getDestroyProgress}.
     *
     * @param level The level.
     * @param pos   The block.
     * @return The progress per tick; 1 or more breaks it at once.
     */
    public float destroyProgress(ServerLevel level, BlockPos pos) {
        player.setOnGround(true);
        var modifiers = holdModifiers();
        try {
            return level.getBlockState(pos).getDestroyProgress(player, level, pos);
        } finally {
            modifiers.run();
        }
    }

    public boolean isBlockProtected(ServerLevel level, BlockPos pos) {
        return level.getServer().isUnderSpawnProtection(level, pos, player);
    }
}
