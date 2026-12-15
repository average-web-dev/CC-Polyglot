// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.hands;

import com.google.common.base.Splitter;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleVerb;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.peripheral.PeripheralEvents;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.ActiveCommand;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TimedDig;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlayer;
import dev.averagewebdev.ccpolyglot.shared.util.DataComponentUtil;
import dev.averagewebdev.ccpolyglot.shared.util.DropConsumer;
import dev.averagewebdev.ccpolyglot.shared.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SignItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * A turtle acting with the item in one of its hands, as a player holding it would (#97): {@code use} is a right
 * click, {@code dig} and {@code attack} a left click on a block or an entity. The turtle's fake player holds the
 * acting hand's item in its main hand and the other hand's in its offhand, and nothing else; drops go into the
 * turtle's inventory.
 * <p>
 * Enchantments apply, the item wears as {@link Config#turtleToolDurability} says (Mending repairs it from the
 * experience of the action), and an item that holds energy is charged from the turtle first.
 */
public final class HandAction {
    /** The longest an item is held in use by one call: 10 seconds. */
    public static final int MAX_USE_TICKS = 200;

    /** The hand swings again after this many ticks while it holds an item in use, as it does while digging. */
    private static final int SWING_TICKS = 8;

    private static final int SIGN_LINES = 4;
    private static final int SIGN_LINE_LENGTH = 15;

    private static final TurtleCommandResult NOTHING_TO_USE = TurtleCommandResult.nothing("Nothing to use here");
    private static final TurtleCommandResult NOTHING_TO_ATTACK = TurtleCommandResult.nothing("Nothing to attack here");
    private static final TurtleCommandResult NOTHING_TO_DIG = TurtleCommandResult.nothing("Nothing to dig here");

    /**
     * How a hand acts.
     *
     * @param sneak Right-click while sneaking: the block's own interaction is skipped (place against a chest instead
     *              of opening it).
     * @param ticks How long to hold the item in use, or {@code null} for the item's default.
     * @param force Dig whatever a player could break, losing the drops when the item does not harvest it.
     * @param text  The text of a sign the use places, or {@code null}.
     * @param look  The direction to look in while using the item on a block or in the air, or {@code null} for where
     *              the turtle looks.
     */
    public record Options(boolean sneak, @Nullable Integer ticks, boolean force, @Nullable String text, @Nullable Vec3 look) {
        public static final Options DEFAULT = new Options(false, null, false, null, null);
    }

    private HandAction() {
    }

    /**
     * Act with a hand.
     *
     * @param turtle    The turtle.
     * @param hand      The hand.
     * @param verb      What to do.
     * @param direction The direction to act in.
     * @param options   How to act.
     * @return The command's result.
     */
    public static TurtleCommandResult act(TurtleAccessInternal turtle, TurtleSide hand, TurtleVerb verb, Direction direction, Options options) {
        charge(turtle, hand);
        return switch (verb) {
            case ATTACK -> attack(turtle, hand, direction);
            case DIG -> dig(turtle, hand, direction, options.force());
            case USE -> use(turtle, hand, direction, options);
        };
    }

    /**
     * How well a hand digs the block in a direction: its progress per tick, as a player's, or a negative value when its
     * item does not harvest the block (or there is none). Energy tools are charged first, as {@code dig} would.
     *
     * @param turtle    The turtle.
     * @param hand      The hand.
     * @param direction The direction.
     * @return The hand's progress per tick, or {@code -1}.
     */
    public static float digScore(TurtleAccessInternal turtle, TurtleSide hand, Direction direction) {
        var level = (ServerLevel) turtle.getLevel();
        var position = turtle.getPosition().relative(direction);
        if (level.isEmptyBlock(position)) return -1;

        charge(turtle, hand);
        var held = Held.load(turtle, hand, direction);
        try {
            if (!held.player.hasCorrectToolForDrops(level.getBlockState(position))) return -1;
            return held.turtlePlayer.destroyProgress(level, position);
        } finally {
            held.player.getInventory().clearContent();
        }
    }

    /** A block side's centre, as a player's click on it would hit. */
    public static BlockHitResult hitResult(BlockPos position, Direction side) {
        var hitX = 0.5 + side.getStepX() * 0.5;
        var hitY = 0.5 + side.getStepY() * 0.5;
        var hitZ = 0.5 + side.getStepZ() * 0.5;
        if (Math.abs(hitY - 0.5) < 0.01) hitY = 0.45;

        return new BlockHitResult(new Vec3(position.getX() + hitX, position.getY() + hitY, position.getZ() + hitZ), side, position, false);
    }

    private static TurtleCommandResult use(TurtleAccessInternal turtle, TurtleSide hand, Direction direction, Options options) {
        var level = (ServerLevel) turtle.getLevel();
        var held = Held.load(turtle, hand, direction);
        var player = held.player;
        player.setShiftKeyDown(options.sneak());
        var keepUsing = false;
        try {
            var result = click(level, turtle, held, direction, options);
            if (result.isSuccess() && player.isUsingItem() && turtle instanceof TurtleBrain brain) {
                var target = target(level, turtle.getPosition(), direction);
                var brushing = target != null && level.getBlockState(target).getBlock() instanceof BrushableBlock ? target : null;
                var ticks = options.ticks() != null ? options.ticks() : defaultUseTicks(player, player.getUseItem(), brushing != null);
                brain.continueOver(new HeldUse(turtle, hand, direction, options.sneak(), ticks, brushing));
                keepUsing = true;
            }
            return result;
        } finally {
            endTick(held, keepUsing);
        }
    }

    private static void endTick(Held held, boolean keepUsing) {
        var player = held.player;
        // Turtles are not ticked as players, so an item's cooldown would never end.
        player.getCooldowns().removeCooldown(player.getMainHandItem().getItem());
        player.setShiftKeyDown(false);
        held.unload(keepUsing);
    }

    private static TurtleCommandResult click(ServerLevel level, TurtleAccessInternal turtle, Held held, Direction direction, Options options) {
        var player = held.player;
        var stack = player.getMainHandItem();
        var sneak = options.sneak();

        var hit = WorldUtil.clip(level, player.position(), player.getViewVector(1.0f), 1.5, null);
        if (hit instanceof EntityHitResult entityHit) {
            var entity = entityHit.getEntity();
            DropConsumer.set(entity, TurtleUtil.dropConsumer(turtle));
            var used = PlatformHelper.get().interactWithEntity(player, entity, entityHit.getLocation());
            TurtleUtil.stopConsuming(turtle);
            if (used) return TurtleCommandResult.success();
        }

        // Entities are found where the turtle looks; blocks and the air are used looking the way asked for.
        if (options.look() != null) held.turtlePlayer.look(options.look());

        var signText = options.text() != null && stack.getItem() instanceof SignItem ? options.text() : null;
        var target = target(level, turtle.getPosition(), direction);
        if (target != null) {
            if (held.turtlePlayer.isBlockProtected(level, target)) return TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot use protected block");

            // A block the hand may not use: sneaking skips its own interaction, while the item is still used on it.
            var denied = level.getBlockState(target).is(CCPolyglotTags.Blocks.TURTLE_HAND_CANNOT_USE);
            if (denied && stack.isEmpty()) return TurtleCommandResult.nothing("Cannot use this block");
            if (denied) player.setShiftKeyDown(true);

            var used = useOn(level, turtle, held, stack, target, direction.getOpposite(), signText);
            player.setShiftKeyDown(sneak);
            if (used) return TurtleCommandResult.success();
        }

        // Turtles place where a player could not: into the space in front, against the block below it or against the
        // turtle itself (a bridge over a gap). Only the item acts there, as when sneaking.
        var front = turtle.getPosition().relative(direction);
        if (!stack.isEmpty() && level.isInWorldBounds(front) && level.getBlockState(front).canBeReplaced()) {
            if (held.turtlePlayer.isBlockProtected(level, front)) return TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot place in protected area");
            player.setShiftKeyDown(true);
            try {
                if (direction.getAxis() != Direction.Axis.Y && isClickable(level, front.below())
                    && useOn(level, turtle, held, stack, front.below(), Direction.UP, signText)) {
                    return TurtleCommandResult.success();
                }
                if (useOn(level, turtle, held, stack, turtle.getPosition(), direction, signText)) return TurtleCommandResult.success();
            } finally {
                player.setShiftKeyDown(sneak);
            }
        }

        if (stack.isEmpty()) return NOTHING_TO_USE;

        // A turtle has no hunger, and eating would only waste the item.
        var animation = stack.getUseAnimation();
        if (animation == UseAnim.EAT || animation == UseAnim.DRINK) return TurtleCommandResult.failure(TurtleErrorCodes.TOOL, "Cannot eat or drink");

        if (usedInAir(level, player)) return TurtleCommandResult.success();

        // Then from the space in front, back towards the turtle, as it places: a bucket empties into the turtle, a boat
        // goes onto the water below it.
        if (level.isInWorldBounds(front) && level.getBlockState(front).canBeReplaced()) {
            held.turtlePlayer.setPosition(turtle, front, direction.getOpposite());
            if (options.look() != null) held.turtlePlayer.look(options.look());
            if (usedInAir(level, player)) return TurtleCommandResult.success();
        }
        return TurtleCommandResult.nothing("Cannot use this item here");
    }

    private static boolean usedInAir(ServerLevel level, ServerPlayer player) {
        var result = player.gameMode.useItem(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND);
        return result.consumesAction() || result == InteractionResult.CONSUME_PARTIAL;
    }

    /**
     * Use the hand's item on a block's face, as a player's right click on it; a sign placed so gets its text.
     *
     * @return Whether something happened.
     */
    private static boolean useOn(
        ServerLevel level, TurtleAccessInternal turtle, Held held, ItemStack stack, BlockPos pos, Direction face, @Nullable String signText
    ) {
        var player = held.player;
        var existing = signText == null ? null : level.getBlockEntity(pos);

        DropConsumer.set(level, pos, TurtleUtil.dropConsumer(turtle));
        var result = player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hitResult(pos, face));
        TurtleUtil.stopConsuming(turtle);
        if (!result.consumesAction()) return false;

        if (signText != null) {
            // The sign replaced the clicked block (grass) or went against it.
            var placed = level.getBlockEntity(pos);
            if (placed == null || placed == existing) placed = level.getBlockEntity(pos.relative(face));
            if (placed instanceof SignBlockEntity sign) setSignText(level, sign, signText);
        }
        return true;
    }

    /**
     * Write a sign's front as a player would after placing it: up to four lines of 15 characters, one or two lines
     * centred.
     */
    private static void setSignText(ServerLevel level, SignBlockEntity sign, String message) {
        var lines = Splitter.on('\n').splitToStream(message).limit(SIGN_LINES).toList();
        var firstLine = lines.size() <= 2 ? 1 : 0;

        var text = new SignText();
        for (var i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            text = text.setMessage(i + firstLine, Component.literal(line.length() > SIGN_LINE_LENGTH ? line.substring(0, SIGN_LINE_LENGTH) : line));
        }
        sign.setText(text, true);
        level.sendBlockUpdated(sign.getBlockPos(), sign.getBlockState(), sign.getBlockState(), Block.UPDATE_ALL);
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
     * hands only within each tick, keeping the same stacks, so the use carries on, and stops as a player's does when
     * the hand no longer holds the same item.
     */
    private static final class HeldUse implements ActiveCommand {
        private final TurtleAccessInternal turtle;
        private final TurtleSide hand;
        private final Direction direction;
        private final boolean sneak;
        private final int ticks;
        private final @Nullable BlockPos brushing;
        private int heldTicks;

        HeldUse(TurtleAccessInternal turtle, TurtleSide hand, Direction direction, boolean sneak, int ticks, @Nullable BlockPos brushing) {
            this.turtle = turtle;
            this.hand = hand;
            this.direction = direction;
            this.sneak = sneak;
            this.ticks = ticks;
            this.brushing = brushing;
        }

        @Override
        public @Nullable TurtleCommandResult tick() {
            var held = Held.load(turtle, hand, direction);
            var player = held.player;
            player.setShiftKeyDown(sneak);
            var keepUsing = false;
            try {
                if (!player.isUsingItem()) return TurtleCommandResult.success();

                player.updatingUsingItem();
                heldTicks++;

                if (brushing != null && !(turtle.getLevel().getBlockState(brushing).getBlock() instanceof BrushableBlock)) {
                    player.stopUsingItem();
                } else if (heldTicks >= ticks && player.isUsingItem()) {
                    player.releaseUsingItem();
                }
                if (!player.isUsingItem()) return TurtleCommandResult.success();

                if (heldTicks % SWING_TICKS == 0 && turtle instanceof TurtleBrain brain) brain.playCosmeticAnimation(TimedDig.swing(hand));
                keepUsing = true;
                return null;
            } finally {
                endTick(held, keepUsing);
            }
        }

        @Override
        public void abort() {
            Held.load(turtle, hand, direction).unload(false);
        }
    }

    private static TurtleCommandResult attack(TurtleAccessInternal turtle, TurtleSide hand, Direction direction) {
        var level = (ServerLevel) turtle.getLevel();
        var held = Held.load(turtle, hand, direction);
        var player = held.player;
        var modifiers = held.turtlePlayer.holdModifiers();
        try {
            var hit = WorldUtil.clip(level, player.position(), player.getViewVector(1.0f), 1.5, null);
            if (!(hit instanceof EntityHitResult entityHit)) return NOTHING_TO_ATTACK;
            var entity = entityHit.getEntity();

            DropConsumer.set(entity, TurtleUtil.dropConsumer(turtle));
            DropConsumer.captureExperience();
            var result = PlatformHelper.get().canAttackEntity(player, entity);
            var attacked = result.consumesAction() || (result == InteractionResult.PASS && entity.isAttackable()
                && !entity.skipAttackInteraction(player)
                && attackEntity(player, direction, entity, (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)));
            held.repairWithExperience(level);
            TurtleUtil.stopConsuming(turtle);
            return attacked ? TurtleCommandResult.success() : NOTHING_TO_ATTACK;
        } finally {
            modifiers.run();
            held.unload(false);
        }
    }

    /**
     * Attack an entity. This is a copy of {@link Player#attack(Entity)}, without sweeping, sounds and particles, which
     * says whether the attack happened.
     *
     * @param player     The fake player doing the attacking.
     * @param direction  The direction the turtle is attacking.
     * @param entity     The entity to attack.
     * @param baseDamage The damage before enchantments.
     * @return Whether we attacked or not.
     * @see Player#attack(Entity)
     */
    private static boolean attackEntity(ServerPlayer player, Direction direction, Entity entity, float baseDamage) {
        var tool = player.getWeaponItem();
        var source = player.damageSources().playerAttack(player);
        var bonusDamage = EnchantmentHelper.modifyDamage(player.serverLevel(), tool, entity, source, baseDamage) - baseDamage;

        // If this is a projectile, attempt to deflect it instead.
        if (entity.getType().is(EntityTypeTags.REDIRECTABLE_PROJECTILE) && entity instanceof Projectile projectile &&
            projectile.deflect(ProjectileDeflection.AIM_DEFLECT, player, player, true)
        ) {
            return true;
        }

        if (baseDamage <= 0 && bonusDamage <= 0) return false;

        var entityVelocity = entity.getDeltaMovement();

        var damage = baseDamage + bonusDamage + tool.getItem().getAttackDamageBonus(entity, baseDamage, source);
        if (!entity.hurt(source, damage)) return false;

        // Special case for armor stands: attack twice to guarantee destroy
        if (entity.isAlive() && entity instanceof ArmorStand) entity.hurt(source, damage);

        var knockBack = EnchantmentHelper.modifyKnockback(player.serverLevel(), tool, entity, source, (float) player.getAttributeValue(Attributes.ATTACK_KNOCKBACK));
        if (knockBack > 0) {
            if (entity instanceof LivingEntity target) {
                target.knockback(knockBack * 0.5, -direction.getStepX(), -direction.getStepZ());
            } else {
                entity.push(direction.getStepX() * knockBack * 0.5, 0.1, direction.getStepZ() * knockBack * 0.5);
            }
        }

        if (entity instanceof ServerPlayer otherPlayer && entity.hurtMarked) {
            otherPlayer.connection.send(new ClientboundSetEntityMotionPacket(entity));
            entity.hurtMarked = false;
            entity.setDeltaMovement(entityVelocity);
        }

        var didHurt = entity instanceof LivingEntity target && tool.hurtEnemy(target, player);
        EnchantmentHelper.doPostAttackEffects(player.serverLevel(), entity, source);
        if (!tool.isEmpty() && entity instanceof LivingEntity living && didHurt) tool.postHurtEnemy(living, player);

        return true;
    }

    /**
     * Dig the block in front with a hand's item, over the ticks it takes (see {@link TimedDig}). Without
     * {@code force} only a block the item harvests; with it anything a player could break, without its drops when the
     * item does not harvest it.
     */
    private static TurtleCommandResult dig(TurtleAccessInternal turtle, TurtleSide hand, Direction direction, boolean force) {
        var level = (ServerLevel) turtle.getLevel();
        var position = turtle.getPosition().relative(direction);
        if (level.isEmptyBlock(position) || WorldUtil.isLiquidBlock(level, position)) return NOTHING_TO_DIG;

        var item = turtle.getHands().get(hand).copy();
        float perTick;
        var held = Held.load(turtle, hand, direction);
        try {
            var state = level.getBlockState(position);
            if (state.getBlock() instanceof GameMasterBlock || held.turtlePlayer.destroyProgress(level, position) <= 0) {
                return TurtleCommandResult.failure(TurtleErrorCodes.UNBREAKABLE, "Cannot break unbreakable block");
            }
            // Nothing is broken without its drops, unless forced: stone needs a pickaxe.
            if (!force && !held.player.hasCorrectToolForDrops(state)) return TurtleCommandResult.failure(TurtleErrorCodes.TOOL, "Cannot break block with this item");
            if (held.turtlePlayer.isBlockProtected(level, position)) return TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot break protected block");
            perTick = TimedDig.progressPerTick(held.turtlePlayer, level, position);
        } finally {
            held.player.getInventory().clearContent();
        }

        return TimedDig.dig(
            turtle, position, perTick, TimedDig.swing(hand),
            () -> ItemStack.isSameItem(turtle.getHands().get(hand), item),
            () -> charge(turtle, hand),
            () -> breakBlock(turtle, hand, direction, position)
        );
    }

    private static TurtleCommandResult breakBlock(TurtleAccessInternal turtle, TurtleSide hand, Direction direction, BlockPos position) {
        var level = (ServerLevel) turtle.getLevel();
        if (level.isEmptyBlock(position) || WorldUtil.isLiquidBlock(level, position)) return NOTHING_TO_DIG;

        var held = Held.load(turtle, hand, direction);
        try {
            if (held.turtlePlayer.isBlockProtected(level, position)) return TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot break protected block");

            // The block drops what it would for a player holding this item: nothing when the item does not harvest it.
            DropConsumer.set(level, position, TurtleUtil.dropConsumer(turtle));
            DropConsumer.captureExperience();
            var before = level.getBlockState(position);
            // A block broken in parts (a cable and its modem) cancels the break on Fabric once it removed one part.
            var broken = held.player.gameMode.destroyBlock(position) || level.getBlockState(position) != before;
            held.repairWithExperience(level);
            TurtleUtil.stopConsuming(turtle);
            return broken ? TurtleCommandResult.success() : TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot break protected block");
        } finally {
            held.unload(false);
        }
    }

    /**
     * Charge a hand's item that holds energy from the turtle's energy, up to its capacity or
     * {@link Config#turtleToolCharge}, whichever is less. The turtle pays for every FE, also when it does not need
     * fuel.
     */
    private static void charge(TurtleAccessInternal turtle, TurtleSide hand) {
        var limit = Config.turtleToolCharge;
        if (limit <= 0 || turtle.getEnergyLevel() <= 0 || turtle.getHands().get(hand).isEmpty()) return;

        var energy = PlatformHelper.get().getEnergyStorage(new PlatformHelper.ItemReference() {
            @Override
            public ItemStack get() {
                return turtle.getHands().get(hand);
            }

            @Override
            public void set(ItemStack stack) {
                turtle.getHands().set(hand, stack);
            }
        });
        if (energy == null || !energy.canReceive()) return;

        var wanted = Math.min(Math.min(energy.getMaxEnergyStored(), limit) - energy.getEnergyStored(), turtle.getEnergyLevel());
        if (wanted <= 0) return;
        var accepted = energy.receiveEnergy((int) wanted, true);
        if (accepted <= 0 || !turtle.consumeEnergy(accepted)) return;

        var received = energy.receiveEnergy(accepted, false);
        if (received < accepted) turtle.addEnergy(accepted - received);
    }

    private static boolean usesDurability(ItemStack stack) {
        return switch (Config.turtleToolDurability) {
            case NEVER -> false;
            case WHEN_ENCHANTED -> isEnchanted(stack);
            case ALWAYS -> true;
        };
    }

    private static boolean isEnchanted(ItemStack stack) {
        // Only what was added to the item counts, not the components it comes with.
        var patch = stack.getComponentsPatch();
        return DataComponentUtil.isPresent(patch, DataComponents.ENCHANTMENTS, x -> !x.isEmpty())
            || DataComponentUtil.isPresent(patch, DataComponents.ATTRIBUTE_MODIFIERS, x -> !x.modifiers().isEmpty());
    }

    /** The hands lent to the turtle's fake player for one tick. */
    private static final class Held {
        private final TurtleAccessInternal turtle;
        private final TurtlePlayer turtlePlayer;
        private final ServerPlayer player;
        private final TurtleSide hand;
        private final ItemStack before;

        private Held(TurtleAccessInternal turtle, TurtlePlayer turtlePlayer, TurtleSide hand) {
            this.turtle = turtle;
            this.turtlePlayer = turtlePlayer;
            this.player = turtlePlayer.player();
            this.hand = hand;
            before = turtle.getHands().get(hand).copy();
        }

        static Held load(TurtleAccessInternal turtle, TurtleSide hand, Direction direction) {
            var held = new Held(turtle, TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction), hand);
            var inventory = held.player.getInventory();
            inventory.clearContent();
            inventory.selected = 0;
            inventory.setItem(0, turtle.getHands().get(hand));
            inventory.offhand.set(0, turtle.getHands().get(other(hand)));
            return held;
        }

        /**
         * Put the hands back into the turtle, and what else the player holds into its inventory.
         *
         * @param keepUsing Keep an item in use: the same stacks go back into the hands, so loading them again on the
         *                  next tick continues the use.
         */
        void unload(boolean keepUsing) {
            if (!keepUsing && player.isUsingItem()) player.stopUsingItem();

            var inventory = player.getInventory();
            var hands = turtle.getHands();
            var main = settle(inventory.getItem(0));
            if (main != hands.get(hand)) hands.set(hand, main);
            var offhand = inventory.offhand.get(0);
            if (offhand != hands.get(other(hand))) hands.set(other(hand), offhand);

            for (var i = 1; i < inventory.items.size(); i++) TurtleUtil.storeItemOrDrop(turtle, inventory.items.get(i));
            for (var stack : inventory.armor) TurtleUtil.storeItemOrDrop(turtle, stack);
            inventory.clearContent();
        }

        /** Apply the durability setting to the acting hand's item after the action, and report it breaking. */
        private ItemStack settle(ItemStack after) {
            if (!usesDurability(before)) {
                // The wear is thrown away, but not what else the action changed (an energy item's charge).
                if (after.isEmpty() && before.isDamageableItem()) return before;
                if (after.is(before.getItem()) && after.getDamageValue() != before.getDamageValue()) {
                    after = after.copy();
                    after.setDamageValue(before.getDamageValue());
                }
            } else if (after.isEmpty() && before.isDamageableItem()) {
                broken();
            }
            return after;
        }

        private void broken() {
            var level = turtle.getLevel();
            level.playSound(null, turtle.getPosition(), SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 0.8f, 0.8f + level.random.nextFloat() * 0.4f);

            var computer = turtle instanceof TurtleBrain brain ? brain.getOwner().getServerComputer() : null;
            if (computer != null) {
                computer.queueEvent(new PeripheralEvents.TurtleToolBroken(
                    hand.name().toLowerCase(Locale.ROOT), BuiltInRegistries.ITEM.getKey(before.getItem()).toString()
                ));
            }
        }

        /**
         * Repair the acting hand's item with Mending from the experience captured during the action, as a player
         * picking up the orbs would. Experience that is not needed stays in the world.
         */
        void repairWithExperience(ServerLevel level) {
            var tool = player.getMainHandItem();
            // An item whose wear is thrown away needs no repair, and should not eat the experience.
            if (tool.isEmpty() || !usesDurability(tool) || !EnchantmentHelper.has(tool, EnchantmentEffectComponents.REPAIR_WITH_XP)) {
                return;
            }

            DropConsumer.useExperience(value -> {
                if (!tool.isDamaged()) return value;
                var repair = EnchantmentHelper.modifyDurabilityToRepairFromXp(level, tool, value);
                if (repair <= 0) return value;

                var repaired = Math.min(repair, tool.getDamageValue());
                tool.setDamageValue(tool.getDamageValue() - repaired);
                return value - repaired * value / repair;
            });
        }
    }

    /**
     * The other hand.
     *
     * @param hand A hand.
     * @return The other one.
     */
    public static TurtleSide other(TurtleSide hand) {
        return hand == TurtleSide.LEFT ? TurtleSide.RIGHT : TurtleSide.LEFT;
    }
}
