// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.turtle.*;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.ActiveCommand;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TimedDig;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlaceCommand;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlayer;
import dev.averagewebdev.ccpolyglot.shared.util.DropConsumer;
import dev.averagewebdev.ccpolyglot.shared.util.InventoryUtil;
import dev.averagewebdev.ccpolyglot.shared.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

/**
 * The mechanical hand: a tool upgrade that acts with the item in the turtle's selected slot, as a player's hand does.
 * {@code use} is a right click, {@code dig} and {@code attack} a left click on a block or an entity.
 */
public class TurtleHand extends AbstractTurtleUpgrade {
    public static final String ADJECTIVE = "upgrade.cc_polyglot.mechanical_hand.adjective";

    /** The longest an item is held in use by one call: 10 seconds. */
    public static final int MAX_USE_TICKS = 200;

    /** The hand swings again after this many ticks while it holds an item in use, as a tool does while digging. */
    private static final int SWING_TICKS = 8;

    private static final TurtleCommandResult NOTHING_TO_USE = TurtleCommandResult.nothing("Nothing to use here");
    private static final TurtleCommandResult NOTHING_TO_ATTACK = TurtleCommandResult.nothing("Nothing to attack here");
    private static final TurtleCommandResult NOTHING_TO_DIG = TurtleCommandResult.nothing("Nothing to dig here");

    /**
     * How the hand acts.
     *
     * @param sneak Right-click while sneaking: the block's own interaction is skipped (place against a chest instead
     *              of opening it).
     * @param ticks How long to hold the item in use, or {@code null} for the item's default.
     * @param force Dig whatever a player could break by hand, losing the drops when the item does not harvest it.
     */
    public record Options(boolean sneak, @Nullable Integer ticks, boolean force) {
        public static final Options DEFAULT = new Options(false, null, false);
    }

    public TurtleHand(ItemStackTemplate stack) {
        super(TurtleUpgradeType.TOOL, ADJECTIVE, stack);
    }

    @Override
    public TurtleCommandResult useTool(ITurtleAccess turtle, TurtleSide side, TurtleVerb verb, Direction direction) {
        return act(turtle, side, verb, direction, Options.DEFAULT);
    }

    /**
     * Act with the selected item.
     *
     * @param turtle    The turtle.
     * @param side      The side the hand is on.
     * @param verb      What to do.
     * @param direction The direction to act in.
     * @param options   How to act.
     * @return The command's result.
     */
    public TurtleCommandResult act(ITurtleAccess turtle, TurtleSide side, TurtleVerb verb, Direction direction, Options options) {
        return switch (verb) {
            case ATTACK -> attack(turtle, direction);
            case DIG -> dig(turtle, side, direction, options.force());
            case USE -> use(turtle, side, direction, options);
        };
    }

    /**
     * Whether the hand refuses an item it would have to aim with: a bow, a crossbow, a trident, a spear, anything thrown
     * or shot,
     * and the items of {@link CCPolyglotTags.Items#TURTLE_HAND_CANNOT_USE}.
     *
     * @param stack The item.
     * @return Whether it is refused.
     */
    public static boolean needsAiming(ItemStack stack) {
        var animation = stack.getUseAnimation();
        return animation == ItemUseAnimation.BOW || animation == ItemUseAnimation.CROSSBOW || animation == ItemUseAnimation.TRIDENT
            || animation == ItemUseAnimation.SPEAR
            || stack.getItem() instanceof ProjectileWeaponItem || stack.getItem() instanceof ProjectileItem
            || stack.is(CCPolyglotTags.Items.TURTLE_HAND_CANNOT_USE);
    }

    private TurtleCommandResult use(ITurtleAccess turtle, TurtleSide side, Direction direction, Options options) {
        var level = (ServerLevel) turtle.getLevel();
        var turtlePlayer = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction);
        var player = turtlePlayer.player();

        turtlePlayer.loadInventory(turtle);
        player.setShiftKeyDown(options.sneak());
        var held = false;
        try {
            var result = click(level, turtle, turtlePlayer, direction, options.sneak());
            if (result.isSuccess() && player.isUsingItem() && turtle instanceof TurtleBrain brain) {
                var target = TurtleHand.target(level, turtle.getPosition(), direction);
                var brushing = target != null && level.getBlockState(target).getBlock() instanceof BrushableBlock ? target : null;
                var ticks = options.ticks() != null ? options.ticks() : defaultUseTicks(player, player.getUseItem(), brushing != null);
                brain.continueOver(new HeldUse(turtle, side, direction, options.sneak(), ticks, brushing));
                held = true;
            }
            return result;
        } finally {
            endTick(turtle, turtlePlayer, held);
        }
    }

    private static void endTick(ITurtleAccess turtle, TurtlePlayer turtlePlayer, boolean keepUsing) {
        var player = turtlePlayer.player();
        // Turtles are not ticked as players, so an item's cooldown would never end.
        player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(player.getMainHandItem()));
        player.setShiftKeyDown(false);
        turtlePlayer.unloadInventory(turtle, keepUsing);
    }

    private static TurtleCommandResult click(ServerLevel level, ITurtleAccess turtle, TurtlePlayer turtlePlayer, Direction direction, boolean sneak) {
        var player = turtlePlayer.player();
        var stack = player.getMainHandItem();
        if (needsAiming(stack)) return TurtleCommandResult.failure(TurtleErrorCodes.TOOL, "Cannot aim with this item");

        var hit = WorldUtil.clip(level, player.position(), player.getViewVector(1.0f), 1.5, null);
        if (hit instanceof EntityHitResult entityHit) {
            var entity = entityHit.getEntity();
            DropConsumer.set(entity);
            var used = PlatformHelper.get().interactWithEntity(player, entityHit);
            stopCollecting(turtle, player);
            if (used) return TurtleCommandResult.success();
        }

        var target = target(level, turtle.getPosition(), direction);
        if (target != null) {
            if (turtlePlayer.isBlockProtected(level, target)) return TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot use protected block");

            // A block the hand may not use: sneaking skips its own interaction, while the item is still used on it.
            var denied = level.getBlockState(target).is(CCPolyglotTags.Blocks.TURTLE_HAND_CANNOT_USE);
            if (denied && stack.isEmpty()) return TurtleCommandResult.nothing("Cannot use this block");
            if (denied) player.setShiftKeyDown(true);

            var blockHit = TurtlePlaceCommand.getHitResult(target, direction.getOpposite());
            DropConsumer.set(level, target);
            var result = player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, blockHit);
            stopCollecting(turtle, player);
            player.setShiftKeyDown(sneak);
            if (result.consumesAction()) return TurtleCommandResult.success();
        }

        if (stack.isEmpty()) return NOTHING_TO_USE;

        // A turtle has no hunger, and eating would only waste the item.
        var animation = stack.getUseAnimation();
        if (animation == ItemUseAnimation.EAT || animation == ItemUseAnimation.DRINK) return TurtleCommandResult.failure(TurtleErrorCodes.TOOL, "Cannot eat or drink");

        var result = player.gameMode.useItem(player, level, stack, InteractionHand.MAIN_HAND);
        // An item held in use (a shield, a brush) is a success too: InteractionResult.CONSUME.
        return result.consumesAction()
            ? TurtleCommandResult.success() : TurtleCommandResult.nothing("Cannot use this item here");
    }

    /**
     * The block a player standing at the turtle would click when looking in {@code direction}: the one in front, or
     * the one behind it when the space in front is empty.
     */
    private static @Nullable BlockPos target(ServerLevel level, BlockPos turtle, Direction direction) {
        var front = turtle.relative(direction);
        if (isClickable(level, front)) return front;
        if (!level.isEmptyBlock(front) && !WorldUtil.isLiquidBlock(level, front)) return null;

        var behind = front.relative(direction);
        return isClickable(level, behind) ? behind : null;
    }

    private static boolean isClickable(ServerLevel level, BlockPos pos) {
        return level.isInWorldBounds(pos) && !level.isEmptyBlock(pos) && !WorldUtil.isLiquidBlock(level, pos);
    }

    private static int defaultUseTicks(ServerPlayer player, ItemStack stack, boolean brushing) {
        var ticks = switch (stack.getUseAnimation()) {
            // A brush brushes until the block is done (see HeldUse), or one moment when there is nothing to brush.
            case BRUSH -> brushing ? stack.getUseDuration(player) : 1;
            case BLOCK, SPYGLASS, TOOT_HORN -> 1;
            default -> stack.getUseDuration(player);
        };
        return Math.clamp(ticks, 1, MAX_USE_TICKS);
    }

    /**
     * An item held in use over real ticks, as a player holding the right mouse button. The fake player borrows the
     * turtle's inventory only within each tick, so the inventory looks unchanged between ticks; it keeps the same
     * stacks, so the use carries on, and stops as a player's does when the selected item is no longer the same.
     */
    private static final class HeldUse implements ActiveCommand {
        private final ITurtleAccess turtle;
        private final TurtleSide side;
        private final Direction direction;
        private final boolean sneak;
        private final int ticks;
        private final @Nullable BlockPos brushing;
        private int held;

        HeldUse(ITurtleAccess turtle, TurtleSide side, Direction direction, boolean sneak, int ticks, @Nullable BlockPos brushing) {
            this.turtle = turtle;
            this.side = side;
            this.direction = direction;
            this.sneak = sneak;
            this.ticks = ticks;
            this.brushing = brushing;
        }

        @Override
        public @Nullable TurtleCommandResult tick() {
            var turtlePlayer = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction);
            var player = turtlePlayer.player();
            turtlePlayer.loadInventory(turtle);
            player.setShiftKeyDown(sneak);
            var keepUsing = false;
            try {
                if (!player.isUsingItem()) return TurtleCommandResult.success();

                player.updatingUsingItem();
                held++;

                if (brushing != null && !(turtle.getLevel().getBlockState(brushing).getBlock() instanceof BrushableBlock)) {
                    player.stopUsingItem();
                } else if (held >= ticks && player.isUsingItem()) {
                    player.releaseUsingItem();
                }
                if (!player.isUsingItem()) return TurtleCommandResult.success();

                if (held % SWING_TICKS == 0 && turtle instanceof TurtleBrain brain) brain.playCosmeticAnimation(TimedDig.swing(side));
                keepUsing = true;
                return null;
            } finally {
                endTick(turtle, turtlePlayer, keepUsing);
            }
        }

        @Override
        public void abort() {
            var turtlePlayer = TurtlePlayer.get(turtle);
            turtlePlayer.loadInventory(turtle);
            turtlePlayer.unloadInventory(turtle);
        }
    }

    private TurtleCommandResult attack(ITurtleAccess turtle, Direction direction) {
        var level = (ServerLevel) turtle.getLevel();
        var turtlePlayer = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction);
        var player = turtlePlayer.player();

        var hit = WorldUtil.clip(level, player.position(), player.getViewVector(1.0f), 1.5, null);
        if (!(hit instanceof EntityHitResult entityHit)) return NOTHING_TO_ATTACK;
        var entity = entityHit.getEntity();

        turtlePlayer.loadInventory(turtle);
        var modifiers = turtlePlayer.holdModifiers();
        try {
            DropConsumer.set(entity);
            var result = PlatformHelper.get().canAttackEntity(player, entity);
            var attacked = result.consumesAction() || (result == InteractionResult.PASS && entity.isAttackable()
                && !entity.skipAttackInteraction(player)
                && TurtleTool.attackEntity(player, direction, entity, (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)));
            stopCollecting(turtle, player);
            return attacked ? TurtleCommandResult.success() : NOTHING_TO_ATTACK;
        } finally {
            modifiers.run();
            turtlePlayer.unloadInventory(turtle);
        }
    }

    /**
     * Dig the block in front with the selected item, over the ticks it takes (see {@link TimedDig}). Without
     * {@code force} only a block the item harvests; with it anything a player could break by hand, without its drops
     * when the item does not harvest it.
     */
    private TurtleCommandResult dig(ITurtleAccess turtle, TurtleSide side, Direction direction, boolean force) {
        var level = (ServerLevel) turtle.getLevel();
        var position = turtle.getPosition().relative(direction);
        if (level.isEmptyBlock(position) || WorldUtil.isLiquidBlock(level, position)) return NOTHING_TO_DIG;

        var turtlePlayer = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction);
        var player = turtlePlayer.player();
        var slot = turtle.getSelectedSlot();
        var item = turtle.getInventory().getItem(slot).copy();

        float perTick;
        turtlePlayer.loadInventory(turtle);
        try {
            var state = level.getBlockState(position);
            if (state.getBlock() instanceof GameMasterBlock || state.getDestroyProgress(player, level, position) <= 0) {
                return TurtleCommandResult.failure(TurtleErrorCodes.UNBREAKABLE, "Cannot break unbreakable block");
            }
            // Nothing is broken without its drops, unless forced: stone needs a pickaxe in the selected slot.
            if (!force && !player.hasCorrectToolForDrops(state)) return TurtleCommandResult.failure(TurtleErrorCodes.TOOL, "Cannot break block with this item");
            if (turtlePlayer.isBlockProtected(level, position)) return TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot break protected block");
            perTick = TimedDig.progressPerTick(turtlePlayer, level, position);
        } finally {
            turtlePlayer.unloadInventory(turtle);
        }

        return TimedDig.dig(
            turtle, position, perTick, TimedDig.swing(side),
            () -> turtle.getSelectedSlot() == slot && ItemStack.isSameItem(turtle.getInventory().getItem(slot), item),
            () -> breakBlock(turtle, direction, position)
        );
    }

    private static TurtleCommandResult breakBlock(ITurtleAccess turtle, Direction direction, BlockPos position) {
        var level = (ServerLevel) turtle.getLevel();
        var turtlePlayer = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction);
        var player = turtlePlayer.player();
        turtlePlayer.loadInventory(turtle);
        try {
            if (turtlePlayer.isBlockProtected(level, position)) return TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot break protected block");

            // The block drops what it would for a player holding this item: nothing when the item does not harvest it.
            DropConsumer.set(level, position);
            var before = level.getBlockState(position);
            // A block broken in parts (a cable and its modem) cancels the break on Fabric once it removed one part.
            var broken = player.gameMode.destroyBlock(position) || level.getBlockState(position) != before;
            stopCollecting(turtle, player);
            return broken ? TurtleCommandResult.success() : TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot break protected block");
        } finally {
            turtlePlayer.unloadInventory(turtle);
        }
    }

    /**
     * Stop collecting drops and put them into the fake player's inventory, which holds the turtle's while the hand
     * acts; unloading it puts them into the turtle. What does not fit is dropped behind the turtle.
     */
    private static void stopCollecting(ITurtleAccess turtle, ServerPlayer player) {
        for (var stack : DropConsumer.stop()) {
            var remainder = InventoryUtil.storeItemsFromOffset(player.getInventory(), stack, 0);
            if (!remainder.isEmpty()) {
                WorldUtil.dropItemStack(turtle.getLevel(), turtle.getPosition(), turtle.getDirection().getOpposite(), remainder);
            }
        }
    }

    @Override
    public UpgradeType<TurtleHand> getType() {
        return ModRegistry.TurtleUpgradeTypes.HAND.get();
    }
}
