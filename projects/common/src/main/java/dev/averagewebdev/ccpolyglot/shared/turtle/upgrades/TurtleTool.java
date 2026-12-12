// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.turtle.*;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.impl.upgrades.TurtleToolSpec;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.peripheral.PeripheralEvents;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TimedDig;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlaceCommand;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlayer;
import dev.averagewebdev.ccpolyglot.shared.util.DataComponentUtil;
import dev.averagewebdev.ccpolyglot.shared.util.DropConsumer;
import dev.averagewebdev.ccpolyglot.shared.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Shearable;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
<<<<<<< HEAD
import net.minecraft.world.item.ShearsItem;
=======
import net.minecraft.world.item.ItemStackTemplate;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.EntityHitResult;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.function.Function;

public class TurtleTool extends AbstractTurtleUpgrade {
    public static final MapCodec<TurtleTool> CODEC = TurtleToolSpec.CODEC.xmap(TurtleTool::new, x -> x.spec);

    private static final TurtleCommandResult UNBREAKABLE = TurtleCommandResult.failure(TurtleErrorCodes.UNBREAKABLE, "Cannot break unbreakable block");
    private static final TurtleCommandResult INEFFECTIVE = TurtleCommandResult.failure(TurtleErrorCodes.TOOL, "Cannot break block with this tool");
    private static final TagKey<Item> MINING_TOOLS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/mining_tool"));

    final TurtleToolSpec spec;
    final @Nullable TagKey<Block> breakable;

    public TurtleTool(TurtleToolSpec spec) {
        super(TurtleUpgradeType.TOOL, spec.adjective(), new ItemStackTemplate(spec.item(), 1, DataComponentPatch.EMPTY));
        this.spec = spec;
        this.breakable = spec.breakable().orElse(null);
    }

    /**
     * A tool upgrade for many items, which keeps the item it was equipped with ({@link GenericTurtleTool}). It is
     * {@linkplain TurtleUpgradeType#BOTH both}: a tool whose item also holds items, fluids or energy is a device too.
     *
     * @param spec       The tool's template; its {@link TurtleToolSpec#item()} is not used.
     * @param ingredient The items shown in recipe viewers.
     */
    protected TurtleTool(TurtleToolSpec spec, Ingredient ingredient) {
        super(TurtleUpgradeType.BOTH, spec.adjective(), ingredient);
        this.spec = spec;
        this.breakable = spec.breakable().orElse(null);
    }

    private TurtleToolDurability consumeDurability() {
        return spec.consumeDurability().orElse(Config.turtleToolDurability);
    }

    @Override
    public boolean isItemSuitable(ItemStack stack) {
        if (consumeDurability() == TurtleToolDurability.NEVER && stack.isDamaged()) return false;
        if (!spec.allowEnchantments() && isEnchanted(stack)) return false;
        return true;
    }

    private static boolean isEnchanted(ItemStack stack) {
        // Only check whether the stack has been modified. We ignore components on the original item.
        var patch = stack.getComponentsPatch();
        return DataComponentUtil.isPresent(patch, DataComponents.ENCHANTMENTS, x -> !x.isEmpty())
            || DataComponentUtil.isPresent(patch, DataComponents.ATTRIBUTE_MODIFIERS, x -> !x.modifiers().isEmpty());
    }

    @Override
    public DataComponentPatch getUpgradeData(ItemStackTemplate stack) {
        return stack.components();
    }

    @Override
    public ItemStackTemplate getUpgradeItem(DataComponentPatch upgradeData) {
        // Copy upgrade data back to the item.
        var item = super.getUpgradeItem(upgradeData);
        return new ItemStackTemplate(item.item(), 1, upgradeData);
    }

<<<<<<< HEAD
    /**
     * The tool equipped on a side, as it is now.
     *
     * @param turtle The turtle.
     * @param side   The side of this upgrade.
     * @return A copy of the tool.
     */
    protected ItemStack getToolStack(ITurtleAccess turtle, TurtleSide side) {
        return getUpgradeItem(turtle.getUpgradeData(side));
=======
    private ItemStack getToolStack(ITurtleAccess turtle, TurtleSide side) {
        var upgradeData = turtle.getUpgradeData(side);
        return super.getUpgradeItem(upgradeData).apply(upgradeData);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    /**
     * Keep a changed tool (worn, repaired, charged) in the turtle.
     *
     * @param turtle The turtle.
     * @param side   The side of this upgrade.
     * @param stack  The tool, of the same item as before.
     */
    protected void storeToolStack(ITurtleAccess turtle, TurtleSide side, ItemStack stack) {
        turtle.setUpgradeData(side, stack.getComponentsPatch());
    }

    private boolean usesDurability(ItemStack stack) {
        return switch (consumeDurability()) {
            case NEVER -> false;
            case WHEN_ENCHANTED -> isEnchanted(stack);
            case ALWAYS -> true;
        };
    }

    private void setToolStack(ITurtleAccess turtle, TurtleSide side, ItemStack oldStack, ItemStack stack) {
        if (!usesDurability(oldStack)) {
            // The wear is thrown away, but not what else the action changed (an energy tool's charge).
            if (stack.isEmpty() || stack.getItem() != oldStack.getItem()) return;
            if (stack.getDamageValue() != oldStack.getDamageValue()) {
                stack = stack.copy();
                stack.setDamageValue(oldStack.getDamageValue());
            }
        } else if (stack.isEmpty()) {
            // If the tool has broken, remove the upgrade!
            turtle.setUpgrade(side, null);
            onBroken(turtle, side, oldStack);
            return;
        }

        // If the tool has changed, no clue what's going on.
<<<<<<< HEAD
        if (stack.getItem() != oldStack.getItem()) return;
=======
        if (!stack.is(spec.item())) return;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        if (!ItemStack.matches(oldStack, stack)) storeToolStack(turtle, side, stack);
    }

    /**
     * Charge a tool that holds energy from the turtle's energy, up to its capacity or {@link Config#turtleToolCharge},
     * whichever is less. The turtle pays for every FE, also when it does not need fuel.
     *
     * @param turtle The turtle.
     * @param side   The side of this upgrade.
     */
    private void charge(ITurtleAccess turtle, TurtleSide side) {
        var limit = Config.turtleToolCharge;
        if (limit <= 0 || turtle.getEnergyLevel() <= 0) return;

        var tool = new ToolReference(turtle, side);
        if (tool.get().isEmpty()) return;
        var energy = PlatformHelper.get().getEnergyStorage(tool);
        if (energy == null || !energy.canReceive()) return;

        var wanted = Math.min(Math.min(energy.getMaxEnergyStored(), limit) - energy.getEnergyStored(), turtle.getEnergyLevel());
        if (wanted <= 0) return;
        var accepted = energy.receiveEnergy((int) wanted, true);
        if (accepted <= 0 || !turtle.consumeEnergy(accepted)) return;

        var received = energy.receiveEnergy(accepted, false);
        if (received < accepted) turtle.addEnergy(accepted - received);
    }

    /** The tool on a side, read once and written back into the turtle when the platform changes it. */
    private final class ToolReference implements PlatformHelper.ItemReference {
        private final ITurtleAccess turtle;
        private final TurtleSide side;
        private ItemStack stack;

        private ToolReference(ITurtleAccess turtle, TurtleSide side) {
            this.turtle = turtle;
            this.side = side;
            stack = getToolStack(turtle, side);
        }

        @Override
        public ItemStack get() {
            return stack;
        }

        @Override
        public void set(ItemStack stack) {
            this.stack = stack;
            if (!stack.isEmpty() && turtle.getUpgrade(side) == TurtleTool.this) storeToolStack(turtle, side, stack);
        }
    }

    /**
     * Whether a tool digs what a pickaxe digs: it is a pickaxe ({@code minecraft:pickaxes}), a mining tool
     * ({@code c:tools/mining_tool}), or its {@code minecraft:tool} component harvests stone.
     *
     * @param stack The tool.
     * @return Whether it is a mining tool.
     */
    public static boolean isMiningTool(ItemStack stack) {
        if (stack.is(ItemTags.PICKAXES) || stack.is(MINING_TOOLS)) return true;
        var tool = stack.get(DataComponents.TOOL);
        return tool != null && tool.isCorrectForDrops(Blocks.STONE.defaultBlockState());
    }

    /**
     * Repair a tool with Mending from the experience captured while it was used, as a player picking up the orbs
     * would. Experience that is not needed stays in the world.
     *
     * @param level The current level.
     * @param tool  The tool in the turtle player's hand, which the next {@link #setToolStack} stores.
     */
    private void repairWithExperience(ServerLevel level, ItemStack tool) {
        // A tool whose wear is thrown away needs no repair, and should not eat the experience.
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

    private void onBroken(ITurtleAccess turtle, TurtleSide side, ItemStack tool) {
        var level = turtle.getLevel();
        level.playSound(null, turtle.getPosition(), SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 0.8f, 0.8f + level.random.nextFloat() * 0.4f);

        var computer = turtle instanceof TurtleBrain brain ? brain.getOwner().getServerComputer() : null;
        if (computer != null) {
            computer.queueEvent(new PeripheralEvents.TurtleToolBroken(
                side.name().toLowerCase(Locale.ROOT), BuiltInRegistries.ITEM.getKey(tool.getItem()).toString()
            ));
        }
    }

    private <T> T withEquippedItem(ITurtleAccess turtle, TurtleSide side, Direction direction, Function<TurtlePlayer, T> action) {
        var turtlePlayer = TurtlePlayer.getWithPosition(turtle, turtle.getPosition(), direction);
        var stack = getToolStack(turtle, side);

        turtlePlayer.loadInventory(stack.copy());

        var result = action.apply(turtlePlayer);

        setToolStack(turtle, side, stack, turtlePlayer.player().getItemInHand(InteractionHand.MAIN_HAND));
        turtlePlayer.player().getInventory().clearContent();

        return result;
    }

    @Override
    public TurtleCommandResult useTool(ITurtleAccess turtle, TurtleSide side, TurtleVerb verb, Direction direction) {
        charge(turtle, side);
        return switch (verb) {
            case ATTACK -> attack(turtle, side, direction);
            case DIG -> dig(turtle, side, direction);
            case USE -> use(turtle, side, direction);
        };
    }

    protected TurtleCommandResult checkBlockBreakable(Level world, BlockPos pos, TurtlePlayer player) {
        var state = world.getBlockState(pos);
        if (state.isAir() || state.getBlock() instanceof GameMasterBlock || state.getDestroyProgress(player.player(), world, pos) <= 0) {
            return UNBREAKABLE;
        }

        // A tool of too low a tier (a wooden pickaxe on iron ore) would break the block without any drops.
        if (!player.player().hasCorrectToolForDrops(state)) return INEFFECTIVE;

        return breakable == null || state.is(breakable) || isTriviallyBreakable(world, pos, state)
            ? TurtleCommandResult.success() : INEFFECTIVE;
    }

    /**
     * Attack an entity.
     *
     * @param turtle    The current turtle.
     * @param side      The side the tool is on.
     * @param direction The direction we're attacking in.
     * @return Whether an attack occurred.
     */
    private TurtleCommandResult attack(ITurtleAccess turtle, TurtleSide side, Direction direction) {
        // Create a fake player, and orient it appropriately
        var world = turtle.getLevel();
        var position = turtle.getPosition();

        final var turtlePlayer = TurtlePlayer.getWithPosition(turtle, position, direction);

        // See if there is an entity present
        var player = turtlePlayer.player();
        var turtlePos = player.position();
        var rayDir = player.getViewVector(1.0f);
        var hit = WorldUtil.clip(world, turtlePos, rayDir, 1.5, null);
        var attacked = false;
        if (hit instanceof EntityHitResult entityHit) {
            // Load up the turtle's inventory
            var stack = getToolStack(turtle, side);
            turtlePlayer.loadInventory(stack.copy());

            var hitEntity = entityHit.getEntity();

            // Start claiming entity drops
<<<<<<< HEAD
            DropConsumer.set(hitEntity, TurtleUtil.dropConsumer(turtle));
            DropConsumer.captureExperience();
=======
            DropConsumer.set(hitEntity);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

            if (stack.getItem() instanceof ShearsItem && hitEntity instanceof Shearable shearable) {
                // Shears shear what they can shear, rather than hurting it.
                attacked = shearable.readyForShearing() && PlatformHelper.get().interactWithEntity(player, hitEntity, entityHit.getLocation());
            } else {
                // Attack the entity
                var result = PlatformHelper.get().canAttackEntity(player, hitEntity);
                if (result.consumesAction()) {
                    attacked = true;
                } else if (result == InteractionResult.PASS && hitEntity.isAttackable() && !hitEntity.skipAttackInteraction(player)) {
                    attacked = attackEntity(player, direction, hitEntity, (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * spec.damageMultiplier());
                }
            }

            repairWithExperience((ServerLevel) world, player.getItemInHand(InteractionHand.MAIN_HAND));

            // Stop claiming drops
            TurtleUtil.stopConsuming(turtle);

            // Put everything we collected into the turtles inventory.
            setToolStack(turtle, side, stack, player.getItemInHand(InteractionHand.MAIN_HAND));
            player.getInventory().clearContent();
        }

        return attacked ? TurtleCommandResult.success() : TurtleCommandResult.nothing("Nothing to attack here");
    }

    /**
     * Attack an entity. This is a copy of {@link Player#attack(Entity)}, with some unwanted features removed (sweeping
     * edge). This is a little limited.
     * <p>
     * Ideally we'd use attack directly (if other mods mixin to that method, we won't support their features).
     * Unfortunately,that doesn't give us any feedback to whether the attack occurred or not (and we don't want to play
     * sounds/particles).
     *
     * @param player     The fake player doing the attacking.
     * @param direction  The direction the turtle is attacking.
     * @param entity     The entity to attack.
     * @param baseDamage The damage before enchantments.
     * @return Whether we attacked or not.
     * @see Player#attack(Entity)
     */
    static boolean attackEntity(ServerPlayer player, Direction direction, Entity entity, float baseDamage) {
        var tool = player.getWeaponItem();
        var source = player.damageSources().playerAttack(player);
        var bonusDamage = EnchantmentHelper.modifyDamage(player.level(), tool, entity, source, baseDamage) - baseDamage;

        // If this is a projectile, attempt to deflect it instead.
        if (entity.is(EntityTypeTags.REDIRECTABLE_PROJECTILE) && entity instanceof Projectile projectile &&
            projectile.deflect(ProjectileDeflection.AIM_DEFLECT, player, EntityReference.of(player), true)
        ) {
            return true;
        }

        if (baseDamage <= 0 && bonusDamage <= 0) return false;

        var entityVelocity = entity.getDeltaMovement();

        // Compute the total damage, and deal it out.
        var damage = baseDamage + bonusDamage + tool.getItem().getAttackDamageBonus(entity, baseDamage, source);
        if (!entity.hurtServer(player.level(), source, damage)) return false;

        // Special case for armor stands: attack twice to guarantee destroy
        if (entity.isAlive() && entity instanceof ArmorStand) entity.hurtServer(player.level(), source, damage);

        // Apply knockback
        var knockBack = EnchantmentHelper.modifyKnockback(player.level(), tool, entity, source, (float) player.getAttributeValue(Attributes.ATTACK_KNOCKBACK));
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

        // Apply remaining enchantments
        EnchantmentHelper.doPostAttackEffects(player.level(), entity, source);

        // Damage the original item stack.
        if (!tool.isEmpty() && entity instanceof LivingEntity living && didHurt) {
            tool.postHurtEnemy(living, player);
        }

        return true;
    }

    /**
     * Dig the block in front, over the ticks it takes to break with this tool (see {@link TimedDig}).
     */
    private TurtleCommandResult dig(ITurtleAccess turtle, TurtleSide side, Direction direction) {
        var level = (ServerLevel) turtle.getLevel();
        var blockPosition = turtle.getPosition().relative(direction);
        if (level.isEmptyBlock(blockPosition) || WorldUtil.isLiquidBlock(level, blockPosition)) {
            return TurtleCommandResult.nothing("Nothing to dig here");
        }

        record Check(TurtleCommandResult result, float perTick) {
        }
        var check = withEquippedItem(turtle, side, direction, turtlePlayer -> {
            var breakable = checkBlockBreakable(level, blockPosition, turtlePlayer);
            return new Check(breakable, breakable.isSuccess() ? TimedDig.progressPerTick(turtlePlayer, level, blockPosition) : 0);
        });
        if (!check.result().isSuccess()) return check.result();

        return TimedDig.dig(
            turtle, blockPosition, check.perTick(), TimedDig.swing(side),
            () -> turtle.getUpgrade(side) == this,
            () -> charge(turtle, side),
            () -> breakBlock(turtle, side, direction, blockPosition)
        );
    }

    private TurtleCommandResult breakBlock(ITurtleAccess turtle, TurtleSide side, Direction direction, BlockPos blockPosition) {
        var level = (ServerLevel) turtle.getLevel();
        return withEquippedItem(turtle, side, direction, turtlePlayer -> {
            if (level.isEmptyBlock(blockPosition) || WorldUtil.isLiquidBlock(level, blockPosition)) {
                return TurtleCommandResult.nothing("Nothing to dig here");
            }

            // Check if we can break the block
            var breakable = checkBlockBreakable(level, blockPosition, turtlePlayer);
            if (!breakable.isSuccess()) return breakable;

            // And break it!
<<<<<<< HEAD
            DropConsumer.set(level, blockPosition, TurtleUtil.dropConsumer(turtle));
            DropConsumer.captureExperience();
            var before = level.getBlockState(blockPosition);
=======
            DropConsumer.set(level, blockPosition);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
            var broken = !turtlePlayer.isBlockProtected(level, blockPosition) && turtlePlayer.player().gameMode.destroyBlock(blockPosition);
            // A block broken in parts (a cable and its modem) cancels the break on Fabric once it removed one part.
            if (!broken && level.getBlockState(blockPosition) != before) broken = true;
            repairWithExperience(level, turtlePlayer.player().getItemInHand(InteractionHand.MAIN_HAND));
            TurtleUtil.stopConsuming(turtle);

            return broken ? TurtleCommandResult.success() : TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot break protected block");
        });
    }

    /**
     * Right-click the block in front with the tool: till with a hoe, make a path with a shovel, strip with an axe.
     */
    private TurtleCommandResult use(ITurtleAccess turtle, TurtleSide side, Direction direction) {
        var level = (ServerLevel) turtle.getLevel();
        return withEquippedItem(turtle, side, direction, turtlePlayer -> {
            var stack = turtlePlayer.player().getItemInHand(InteractionHand.MAIN_HAND);
            if (useTool(level, turtle, turtlePlayer, stack, direction)) return TurtleCommandResult.success();

            var position = turtle.getPosition().relative(direction);
            return level.isEmptyBlock(position) && (direction != Direction.DOWN || level.isEmptyBlock(position.below()))
                ? TurtleCommandResult.nothing("Nothing to use here")
                : TurtleCommandResult.nothing("Cannot use this tool here");
        });
    }

    /**
     * Attempt to use a tool against a block.
     *
     * @param level        The current level.
     * @param turtle       The current turtle.
     * @param turtlePlayer The turtle player, already positioned and with a stack equipped.
     * @param stack        The current tool's stack.
     * @param direction    The direction this action occurs in.
     * @return Whether the tool was successfully used.
     */
    private static boolean useTool(ServerLevel level, ITurtleAccess turtle, TurtlePlayer turtlePlayer, ItemStack stack, Direction direction) {
        var position = turtle.getPosition().relative(direction);
        // Allow digging one extra block below the turtle, as you can't till dirt/flatten grass if there's a block
        // above.
        if (direction == Direction.DOWN && level.isEmptyBlock(position)) position = position.relative(direction);

        if (!level.isInWorldBounds(position) || level.isEmptyBlock(position) || turtlePlayer.isBlockProtected(level, position)) {
            return false;
        }

        var hit = TurtlePlaceCommand.getHitResult(position, direction.getOpposite());
        var result = PlatformHelper.get().useOn(turtlePlayer.player(), stack, hit);
        return switch (result) {
            case PlatformHelper.UseOnResult.Handled handled -> handled.result().consumesAction();
            case PlatformHelper.UseOnResult.Continue canUse ->
                canUse.item() && stack.useOn(new UseOnContext(turtlePlayer.player(), InteractionHand.MAIN_HAND, hit)).consumesAction();
        };
    }

    private static boolean isTriviallyBreakable(BlockGetter reader, BlockPos pos, BlockState state) {
        return state.is(CCPolyglotTags.Blocks.TURTLE_ALWAYS_BREAKABLE)
            // Allow breaking any "instabreak" block.
            || state.getDestroySpeed(reader, pos) == 0;
    }

    @Override
    public UpgradeType<? extends TurtleTool> getType() {
        return ModRegistry.TurtleUpgradeTypes.TOOL.get();
    }
}
