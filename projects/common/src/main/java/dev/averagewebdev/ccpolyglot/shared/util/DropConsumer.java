// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

import static dev.averagewebdev.ccpolyglot.core.util.Nullability.assertNonNull;

public final class DropConsumer {
    private DropConsumer() {
    }

    private static @Nullable Function<ItemStack, ItemStack> dropConsumer;
    private static @Nullable List<ItemStack> remainingDrops;
    private static @Nullable Level dropWorld;
    private static @Nullable AABB dropBounds;
    private static @Nullable Entity dropEntity;
    private static @Nullable List<Experience> experience;

    private record Experience(Vec3 position, int value) {
    }

    public static void set(Entity entity, Function<ItemStack, ItemStack> consumer) {
        dropConsumer = consumer;
        remainingDrops = new ArrayList<>();
        dropEntity = entity;
        dropWorld = entity.level();
        dropBounds = new AABB(entity.blockPosition()).inflate(2, 2, 2);
    }

    public static void set(Level world, BlockPos pos, Function<ItemStack, ItemStack> consumer) {
        dropConsumer = consumer;
        remainingDrops = new ArrayList<>(2);
        dropEntity = null;
        dropWorld = world;
        dropBounds = new AABB(pos).inflate(2, 2, 2);
    }

    /**
     * Also capture experience orbs spawned while capturing drops, so they can be {@linkplain #useExperience(IntUnaryOperator) used}.
     * What is left is spawned again when capturing ends.
     */
    public static void captureExperience() {
        if (remainingDrops == null) throw new IllegalStateException("Not currently capturing");
        experience = new ArrayList<>();
    }

    /**
     * Use the captured experience.
     *
     * @param use Called with the value of each captured orb, returning the value left over.
     */
    public static void useExperience(IntUnaryOperator use) {
        var captured = experience;
        if (captured == null) return;
        captured.replaceAll(orb -> new Experience(orb.position(), use.applyAsInt(orb.value())));
    }

    public static List<ItemStack> clear() {
        var remainingStacks = remainingDrops;
        if (remainingStacks == null) throw new IllegalStateException("Not currently capturing");

        var capturedExperience = experience;
        var world = dropWorld;
        experience = null;
        dropConsumer = null;
        remainingDrops = null;
        dropEntity = null;
        dropWorld = null;
        dropBounds = null;

        if (capturedExperience != null && world != null) {
            for (var orb : capturedExperience) {
                if (orb.value() <= 0) continue;
                var pos = orb.position();
                world.addFreshEntity(new ExperienceOrb(world, pos.x(), pos.y(), pos.z(), orb.value()));
            }
        }

        return remainingStacks;
    }

    public static void clearAndDrop(Level world, BlockPos pos, @Nullable Direction direction) {
        var remainingDrops = clear();
        for (var remaining : remainingDrops) WorldUtil.dropItemStack(world, pos, direction, remaining);
    }

    private static void handleDrops(ItemStack stack) {
        var remaining = assertNonNull(dropConsumer).apply(stack);
        if (!remaining.isEmpty()) assertNonNull(remainingDrops).add(remaining);
    }

    public static boolean onEntitySpawn(Entity entity) {
        var capturedExperience = experience;
        if (capturedExperience != null && dropWorld == entity.level() && entity instanceof ExperienceOrb orb
            && assertNonNull(dropBounds).contains(entity.position())) {
            capturedExperience.add(new Experience(orb.position(), orb.getValue()));
            return true;
        }

        // Capture any nearby item spawns
        if (dropWorld == entity.level() && entity instanceof ItemEntity item
            && assertNonNull(dropBounds).contains(entity.position())) {
            handleDrops(item.getItem());
            return true;
        }

        return false;
    }

    public static boolean onLivingDrop(Entity entity, ItemStack stack) {
        if (entity != dropEntity) return false;

        handleDrops(stack);
        return true;
    }
}
