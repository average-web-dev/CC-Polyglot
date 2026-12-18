// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.pocket.items;

import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.annotations.FabricOverride;
import dev.averagewebdev.ccpolyglot.annotations.ForgeOverride;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.*;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.ComputerMenuWithoutInventory;
import dev.averagewebdev.ccpolyglot.shared.computer.items.ServerComputerReference;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigSpec;
import dev.averagewebdev.ccpolyglot.shared.network.container.ComputerContainerData;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketActions;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketEnergy;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketModuleContents;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketServerComputer;
import dev.averagewebdev.ccpolyglot.shared.pocket.inventory.PocketComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerEventHooks;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttributeValues;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlots;
import dev.averagewebdev.ccpolyglot.shared.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.Objects;
import java.util.function.Consumer;

public class PocketComputerItem extends Item {
    private final ComputerFamily family;
    private final CarrierTier tier;

    public PocketComputerItem(Properties settings, ComputerFamily family, CarrierTier tier) {
        super(settings);
        this.family = family;
        this.tier = tier;
    }

    /**
     * Tick a pocket computer.
     *
     * @param stack  The current pocket computer stack.
     * @param holder The entity holding the pocket item.
     * @param brain  The pocket brain.
     */
    public void tick(ItemStack stack, PocketHolder holder, PocketBrain brain) {
        brain.updateFromItem(stack);
        PocketEnergy.evenOut(brain);

        brain.tick();

        // Sync pocket state back to the item
        if (updateItem(stack, brain)) holder.setChanged();
    }

    /**
     * Copy properties from the brain back to the item stack.
     *
     * @param stack The current pocket computer stack.
     * @param brain The current pocket brain.
     * @return Whether the item was changed.
     */
    private boolean updateItem(ItemStack stack, PocketBrain brain) {
        var changed = brain.updateItem(stack);
        var computer = brain.computer();

        // Sync label
        var label = computer.getLabel();
        if (!Objects.equals(label, getLabel(stack))) {
            changed = true;
            DataComponentUtil.setCustomName(stack, label);
        }

        var on = computer.isOn();
        if (on != isMarkedOn(stack)) {
            changed = true;
            stack.set(ModRegistry.DataComponents.ON.get(), on);
        }

        return changed;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level world, Entity entity, int compartmentSlot, boolean selected) {
        // This (in vanilla at least) is only called for players. Don't bother to handle other entities.
        if (world.isClientSide || !(entity instanceof ServerPlayer player)) return;

        // Find the actual slot the item exists in, aborting if it can't be found.
        var slot = InventoryUtil.getInventorySlotFromCompartment(player, compartmentSlot, stack);
        if (slot < 0) return;

        // If we're in the inventory, create a computer and keep it alive.
        var holder = new PocketHolder.PlayerHolder(player, slot);
        var brain = getOrCreateBrain(holder, stack);
        brain.computer().keepAlive();
        tick(stack, holder, brain);
        PlayerEventHooks.watch(player, brain);
    }

    @ForgeOverride
    public boolean onEntityItemUpdate(ItemStack stack, ItemEntity entity) {
        var level = entity.level();
        if (level.isClientSide || level.getServer() == null) return false;

        // If we're an item entity, tick an already existing computer (as to update the position), but do not keep the
        // computer alive.
        var holder = new PocketHolder.ItemEntityHolder(entity);
        var brain = getBrain(holder, stack);
        if (brain != null) tick(stack, holder, brain);

        return false;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!world.isClientSide) {
            var holder = new PocketHolder.PlayerHolder((ServerPlayer) player, InventoryUtil.getHandSlot(player, hand));
            var brain = getOrCreateBrain(holder, stack);
            var computer = brain.computer();
            computer.turnOn();

            var stop = false;
            for (var slot : brain.slots()) {
                var upgrade = slot.getUpgrade();
                if (upgrade == null || !slot.isActive()) continue;
                stop = upgrade.upgrade().onRightClick(world, slot.access(), slot.device());
                // Sync back just in case. We don't need to setChanged, as we'll return the item anyway.
                updateItem(stack, brain);
                if (stop) break;
            }

            if (!stop && hand == InteractionHand.MAIN_HAND) {
                PlatformHelper.get().openMenu(
                    player, stack.getHoverName(),
                    (id, inventory, entity) -> PocketComputerMenu.ofBrain(id, inventory, p -> holder.isValid(computer), brain, holder.slot()),
                    new PocketComputerMenu.Data(new ComputerContainerData(computer, stack), holder.slot())
                );
            } else if (!stop) {
                openTypingMenu(player, stack, holder, computer);
            }
        }
        return new InteractionResultHolder<>(InteractionResult.sidedSuccess(world.isClientSide), stack);
    }

    /** Held in the offhand, a pocket computer is only typed into: the screen shows no terminal. */
    private static void openTypingMenu(Player player, ItemStack stack, PocketHolder holder, ServerComputer computer) {
        PlatformHelper.get().openMenu(player, stack.getHoverName(), (id, inventory, entity) -> new ComputerMenuWithoutInventory(
            ModRegistry.Menus.POCKET_COMPUTER_NO_TERM.get(), id, inventory,
            p -> holder.isValid(computer),
            computer
        ), new ComputerContainerData(computer, stack));
    }

    @Override
    public Component getName(ItemStack stack) {
        var baseString = getDescriptionId(stack);
        // Named after the first module.
        var upgrade = getUpgrade(stack);
        if (upgrade != null) {
            return Component.translatable(baseString + ".upgraded", upgrade.getAdjective());
        } else {
            return super.getName(stack);
        }
    }

    @ForgeOverride
    public String getCreatorModId(ItemStack stack) {
        var upgrade = getUpgradeWithData(stack);
        return upgrade != null ? PocketUpgrades.instance().getOwner(upgrade.holder()) : CCPolyglotAPI.MOD_ID;
    }

    @FabricOverride
    public String getCreatorNamespace(ItemStack stack) {
        return getCreatorModId(stack);
    }

    @ForgeOverride
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged
            || oldStack.getItem() != newStack.getItem()
            || oldStack.getCount() != newStack.getCount()
            || !Objects.equals(oldStack.get(ModRegistry.DataComponents.COMPUTER_ID.get()), newStack.get(ModRegistry.DataComponents.COMPUTER_ID.get()));
    }

    @FabricOverride
    public boolean allowComponentsUpdateAnimation(Player player, InteractionHand hand, ItemStack oldStack, ItemStack newStack) {
        return shouldCauseReequipAnimation(oldStack, newStack, false);
    }

    /**
     * Get (or create) the pocket brain and turn it on, ready for the player to interact with.
     *
     * @param stack  The pocket computer stack.
     * @param holder The holder of the pocket computer.
     * @return The pocket brain.
     */
    public PocketBrain getOrCreateBrain(PocketHolder holder, ItemStack stack) {
        var server = holder.level().getServer();
        var registry = ServerContext.get(server).registry();
        {
            var computer = getServerComputer(registry, stack);
            if (computer != null) {
                var brain = computer.getBrain();
                brain.updateHolder(holder);
                return brain;
            }
        }

        var computerID = NonNegativeId.getOrCreate(server, stack, ModRegistry.DataComponents.COMPUTER_ID.get(), IDAssigner.COMPUTER);
        var brain = new PocketBrain(
            holder, getTier(), PocketModuleContents.of(stack),
            stack.getOrDefault(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.EMPTY),
            stack.getOrDefault(ModRegistry.DataComponents.POCKET_CRAFTING.get(), ItemContainerContents.EMPTY),
            DyedItemColor.getOrDefault(stack, -1),
            ServerComputer.properties(computerID, getFamily())
                .label(getLabel(stack))
                .storageCapacity(StorageCapacity.getOrDefault(stack.get(ModRegistry.DataComponents.STORAGE_CAPACITY.get()), -1))
                .terminalSize(stack.getOrDefault(
                    ModRegistry.DataComponents.TERMINAL_SIZE.get(),
                    new TerminalSize(ConfigSpec.pocketTermWidth.get(), ConfigSpec.pocketTermHeight.get())
                ))
        );
        var computer = brain.computer();

        stack.set(ModRegistry.DataComponents.COMPUTER.get(), new ServerComputerReference(registry.getSessionID(), computer.register()));

        // Create the peripheral and turn the computer on only *after* the instance id is on the stack: only then is the
        // holder valid, so the upgrade can read its data.
        assert holder.isValid(computer);
        brain.invalidatePeripherals();
        if (isMarkedOn(stack)) computer.turnOn();

        updateItem(stack, brain);

        holder.setChanged();

        return brain;
    }

    public @Nullable PocketBrain getBrain(PocketHolder holder, ItemStack stack) {
        var computer = getServerComputer(holder.level().getServer(), stack);
        if (computer == null) return null;

        var brain = computer.getBrain();
        brain.updateHolder(holder);
        return brain;
    }

    /**
     * A player pressed an action key: each pocket computer they carry gets {@code pocket_action} if one of its processes
     * registered the action.
     *
     * @param player The player.
     * @param action The action, from 1 to {@link PocketActions#COUNT}; others are ignored.
     */
    public static void pressAction(ServerPlayer player, int action) {
        if (action < 1 || action > PocketActions.COUNT) return;
        forEachCarried(player, computer -> computer.pressAction(action));
    }

    /**
     * Run an action for each pocket computer a player carries that is running, once per computer.
     *
     * @param player The player.
     * @param action The action.
     */
    public static void forEachCarried(ServerPlayer player, Consumer<PocketServerComputer> action) {
        var registry = ServerContext.get(player.server).registry();
        var seen = new HashSet<PocketServerComputer>();
        var inventory = player.getInventory();
        for (var i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (!(stack.getItem() instanceof PocketComputerItem)) continue;
            var computer = getServerComputer(registry, stack);
            if (computer != null && seen.add(computer)) action.accept(computer);
        }
    }

    public static boolean isServerComputer(ServerComputer computer, ItemStack stack) {
        return stack.getItem() instanceof PocketComputerItem
            && getServerComputer(computer.getLevel().getServer(), stack) == computer;
    }

    private static @Nullable PocketServerComputer getServerComputer(ServerComputerRegistry registry, ItemStack stack) {
        return (PocketServerComputer) ServerComputerReference.get(stack, registry);
    }

    private static @Nullable PocketServerComputer getServerComputer(MinecraftServer server, ItemStack stack) {
        return getServerComputer(ServerContext.get(server).registry(), stack);
    }

    @Override
    public void onCraftedPostProcess(ItemStack stack, Level level) {
        var server = level.getServer();
        if (server == null) return;

        var computer = getServerComputer(server, stack);
        if (computer == null) return;

        // Crafting and smithing copy every component, the computer reference included. If the family or the tier
        // changed (normal to advanced, advanced to netherite), drop the old computer at once so that a new one with
        // the right family and tier is created.
        if (computer.getFamily() != family || computer.getBrain().tier() != tier) {
            computer.close();
            stack.remove(ModRegistry.DataComponents.COMPUTER.get());
            return;
        }

        // Normally we treat the computer instance as the source of truth, and copy the computer's state back to the
        // item. However, if we've just crafted the computer with an upgrade, we should sync the other way, and update
        // the computer.
        var brain = computer.getBrain();
        brain.loadFromItem(stack);
        brain.setColour(DyedItemColor.getOrDefault(stack, -1));
    }

    public ComputerFamily getFamily() {
        return family;
    }

    /**
     * The tier of this pocket computer.
     *
     * @return Its tier.
     */
    public CarrierTier getTier() {
        return tier;
    }

    // IMedia

    private @Nullable String getLabel(ItemStack stack) {
        return DataComponentUtil.getCustomName(stack);
    }

    private static boolean isMarkedOn(ItemStack stack) {
        return stack.getOrDefault(ModRegistry.DataComponents.ON.get(), false);
    }

    /**
     * The attribute values of a pocket computer's item, from its upgrades.
     *
     * @param stack      The pocket computer.
     * @param registries The registries, with the upgrade definitions.
     * @return Its values.
     */
    public static CarrierAttributeValues getAttributes(ItemStack stack, HolderLookup.Provider registries) {
        var tier = stack.getItem() instanceof PocketComputerItem pocket ? pocket.getTier() : CarrierTier.BASIC;
        var upgrades = stack.getOrDefault(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.EMPTY);
        return UpgradeSlots.values(registries, CarrierKind.POCKET, tier, upgrades.nonEmptyItems());
    }

    /**
     * The module slots of a pocket computer's item.
     *
     * @param stack      The pocket computer.
     * @param registries The registries, with the upgrade definitions.
     * @return The number of slots.
     */
    public static int getModuleSlots(ItemStack stack, HolderLookup.Provider registries) {
        return Math.min(PocketBrain.MAX_MODULES, getAttributes(stack, registries).getInt(ModRegistry.CarrierAttributes.MODULE_SLOTS.get()));
    }

    /**
     * A pocket computer's item with an upgrade in its first free upgrade slot.
     *
     * @param stack      The pocket computer.
     * @param registries The registries, with the upgrade definitions.
     * @param upgrade    The upgrade's item; one of it goes in.
     * @return A new stack of one, or an empty stack if the item is no upgrade for pocket computers or there is no free
     * upgrade slot.
     */
    public static ItemStack withUpgrade(ItemStack stack, HolderLookup.Provider registries, ItemStack upgrade) {
        if (!(stack.getItem() instanceof PocketComputerItem pocket) || UpgradeDefinition.find(registries, upgrade, CarrierKind.POCKET) == null) {
            return ItemStack.EMPTY;
        }

        var items = NonNullList.withSize(UpgradeSlots.MAX_SLOTS, ItemStack.EMPTY);
        stack.getOrDefault(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.EMPTY).copyInto(items);
        for (var slot = 0; slot < UpgradeSlots.count(pocket.getTier()); slot++) {
            if (!items.get(slot).isEmpty()) continue;
            items.set(slot, upgrade.copyWithCount(1));
            var result = stack.copyWithCount(1);
            result.set(ModRegistry.DataComponents.POCKET_UPGRADES.get(), ItemContainerContents.fromItems(items));
            return result;
        }
        return ItemStack.EMPTY;
    }

    /**
     * A pocket computer's item with a module in its first free module slot.
     *
     * @param stack      The pocket computer.
     * @param registries The registries, with the upgrade definitions.
     * @param module     The module.
     * @return A new stack of one, or an empty stack if it has no free module slot.
     */
    public static ItemStack withModule(ItemStack stack, HolderLookup.Provider registries, UpgradeData<IPocketUpgrade> module) {
        if (!(stack.getItem() instanceof PocketComputerItem)) return ItemStack.EMPTY;
        var slot = PocketModuleContents.of(stack).firstFree(getModuleSlots(stack, registries));
        if (slot < 0) return ItemStack.EMPTY;
        var result = stack.copyWithCount(1);
        PocketModuleContents.set(result, slot, module);
        return result;
    }

    /**
     * The first module of a pocket computer's item: what it is named after.
     *
     * @param stack The pocket computer.
     * @return The module, or {@code null} if it has none.
     */
    public static @Nullable IPocketUpgrade getUpgrade(ItemStack stack) {
        var upgrade = getUpgradeWithData(stack);
        return upgrade == null ? null : upgrade.upgrade();
    }

    /**
     * The first module of a pocket computer's item, with its data.
     *
     * @param stack The pocket computer.
     * @return The module, or {@code null} if it has none.
     */
    public static @Nullable UpgradeData<IPocketUpgrade> getUpgradeWithData(ItemStack stack) {
        var modules = PocketModuleContents.of(stack).modules();
        return modules.isEmpty() ? null : modules.getFirst().module();
    }
}
