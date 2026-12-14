// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.AbstractComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.network.container.ComputerContainerData;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

public final class TurtleMenu extends AbstractComputerMenu {
    public static final int BORDER = 8;
    public static final int PLAYER_START_Y = 134;
    public static final int TURTLE_START_X = SIDEBAR_WIDTH + 175;
    public static final int PLAYER_START_X = SIDEBAR_WIDTH + BORDER;
    public static final int UPGRADE_START_X = SIDEBAR_WIDTH + 254;
    /** The burner's slot, under the flame, level with the turtle inventory's last row. */
    public static final int BURNER_Y = PLAYER_START_Y + 1 + 3 * 18;
    /** The burner's flame (14 × 14), between the upgrade slots and the burner. */
    public static final int FLAME_X = UPGRADE_START_X + 1;
    public static final int FLAME_Y = PLAYER_START_Y + 38;
    public static final int FLAME_SIZE = 14;
    /** The energy gauge right of the slots: its inside, from the first upgrade slot down to the burner. */
    public static final int ENERGY_X = UPGRADE_START_X + 19;
    public static final int ENERGY_Y = PLAYER_START_Y + 1;
    public static final int ENERGY_WIDTH = 4;
    public static final int ENERGY_HEIGHT = 70;

    private static final int TURTLE_SLOTS = 16;
    private static final int PLAYER_SLOTS_END = TURTLE_SLOTS + 36;
    private static final int BURNER_SLOT = PLAYER_SLOTS_END + 2;

    private final ContainerData data;

    private TurtleMenu(
        int id, Predicate<Player> canUse, ComputerFamily family, @Nullable ServerComputer computer, @Nullable ComputerContainerData menuData,
        Inventory playerInventory, Container inventory, Container turtleUpgrades, Container burner, ContainerData data
    ) {
        super(ModRegistry.Menus.TURTLE.get(), id, canUse, family, computer, menuData);
        this.data = data;
        addDataSlots(data);

        // Turtle inventory
        for (var y = 0; y < 4; y++) {
            for (var x = 0; x < 4; x++) {
                addSlot(new Slot(inventory, x + y * 4, TURTLE_START_X + 1 + x * 18, PLAYER_START_Y + 1 + y * 18));
            }
        }

        // Player inventory
        for (var y = 0; y < 3; y++) {
            for (var x = 0; x < 9; x++) {
                addSlot(new Slot(playerInventory, x + y * 9 + 9, PLAYER_START_X + x * 18, PLAYER_START_Y + 1 + y * 18));
            }
        }

        // Player hotbar
        for (var x = 0; x < 9; x++) {
            addSlot(new Slot(playerInventory, x, PLAYER_START_X + x * 18, PLAYER_START_Y + 3 * 18 + 5));
        }

        // Turtle upgrades
        var registries = playerInventory.player.level().registryAccess();
        addSlot(new UpgradeSlot(turtleUpgrades, registries, TurtleSide.LEFT, 0, UPGRADE_START_X, PLAYER_START_Y + 1));
        addSlot(new UpgradeSlot(turtleUpgrades, registries, TurtleSide.RIGHT, 1, UPGRADE_START_X, PLAYER_START_Y + 1 + 18));

        addSlot(new BurnerSlot(burner, UPGRADE_START_X, BURNER_Y));
    }

    public static TurtleMenu ofBrain(int id, Inventory player, TurtleBrain turtle) {
        return new TurtleMenu(
            // Laziness in turtle.getOwner() is important here!
            id, p -> turtle.getOwner().stillValid(p), turtle.getFamily(), turtle.getOwner().createServerComputer(), null,
            player, turtle.getInventory(), new UpgradeContainer(turtle), new BurnerContainer(turtle.getBurner()),
            new TurtleMenuData(turtle)
        );
    }

    public static TurtleMenu ofMenuData(int id, Inventory player, ComputerContainerData data) {
        return new TurtleMenu(
            id, x -> true, data.family(), null, data,
            player, new SimpleContainer(TurtleBlockEntity.INVENTORY_SIZE), new SimpleContainer(2), new SimpleContainer(1),
            new SimpleContainerData(TurtleMenuData.COUNT)
        );
    }

    public int getSelectedSlot() {
        return data.get(TurtleMenuData.SELECTED);
    }

    public int getEnergy() {
        return TurtleMenuData.join(data.get(TurtleMenuData.ENERGY_LOW), data.get(TurtleMenuData.ENERGY_HIGH));
    }

    public int getEnergyCapacity() {
        return TurtleMenuData.join(data.get(TurtleMenuData.CAPACITY_LOW), data.get(TurtleMenuData.CAPACITY_HIGH));
    }

    /**
     * What is left of the burner's flame.
     *
     * @return {@code 0} while no flame burns, else from just above {@code 0} up to {@code 1}.
     */
    public float getFlame() {
        return (float) data.get(TurtleMenuData.FLAME) / TurtleMenuData.FLAME_SCALE;
    }

    /**
     * The tank that feeds the burner.
     *
     * @return Its side, or {@code null} if none feeds it.
     */
    public @Nullable TurtleSide getFeeder() {
        return switch (data.get(TurtleMenuData.FEEDER)) {
            case 1 -> TurtleSide.LEFT;
            case 2 -> TurtleSide.RIGHT;
            default -> null;
        };
    }

    private ItemStack tryItemMerge(Player player, int slotNum, int firstSlot, int lastSlot, boolean reverse) {
        return tryItemMerge(player, slotNum, false, firstSlot, lastSlot, reverse);
    }

    /** Move a slot's stack, into the burner first if {@code burnerFirst} and it may go there. */
    private ItemStack tryItemMerge(Player player, int slotNum, boolean burnerFirst, int firstSlot, int lastSlot, boolean reverse) {
        var slot = slots.get(slotNum);
        var originalStack = ItemStack.EMPTY;
        if (slot != null && slot.hasItem()) {
            var clickedStack = slot.getItem();
            originalStack = clickedStack.copy();
            var moved = burnerFirst && slots.get(BURNER_SLOT).mayPlace(clickedStack)
                && moveItemStackTo(clickedStack, BURNER_SLOT, BURNER_SLOT + 1, false);
            if (!clickedStack.isEmpty()) moved |= moveItemStackTo(clickedStack, firstSlot, lastSlot, reverse);
            if (!moved) return ItemStack.EMPTY;

            if (clickedStack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (clickedStack.getCount() != originalStack.getCount()) {
                slot.onTake(player, clickedStack);
            } else {
                return ItemStack.EMPTY;
            }
        }
        return originalStack;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotNum) {
        if (slotNum >= 0 && slotNum < TURTLE_SLOTS) {
            return tryItemMerge(player, slotNum, TURTLE_SLOTS, PLAYER_SLOTS_END, true);
        } else if (slotNum == BURNER_SLOT) {
            return tryItemMerge(player, slotNum, TURTLE_SLOTS, PLAYER_SLOTS_END, true);
        } else if (slotNum >= TURTLE_SLOTS && slotNum < PLAYER_SLOTS_END) {
            // Fuel and energy items go into the burner first.
            return tryItemMerge(player, slotNum, true, 0, TURTLE_SLOTS, false);
        } else if (slotNum >= PLAYER_SLOTS_END) {
            return tryItemMerge(player, slotNum, 0, TURTLE_SLOTS, false);
        }
        return ItemStack.EMPTY;
    }
}
