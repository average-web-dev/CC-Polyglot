// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.AbstractComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.network.container.ComputerContainerData;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.shared.upgrade.PartSlot;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlots;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlotsContainer;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.CraftingGrid;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.GridResult;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.GridSlot;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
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
    /** The tab right of the turtle's inventory: the burner and the energy gauge (further right by {@link #getGrowth()}). */
    public static final int SIDE_TAB_X = SIDEBAR_WIDTH + 254;
    /** The hands' slots, at the top of the side tab: left, then right below it. */
    public static final int HANDS_Y = PLAYER_START_Y + 1;
    /** The burner's slot, under the flame, level with the turtle inventory's last row. */
    public static final int BURNER_Y = PLAYER_START_Y + 1 + 3 * 18;
    /** The burner's flame (14 × 14), above the burner. */
    public static final int FLAME_X = SIDE_TAB_X + 1;
    public static final int FLAME_Y = PLAYER_START_Y + 38;
    public static final int FLAME_SIZE = 14;
    /** The energy gauge right of the slots: its inside, from the tab's top down to the burner. */
    public static final int ENERGY_X = SIDE_TAB_X + 19;
    public static final int ENERGY_Y = PLAYER_START_Y + 1;
    public static final int ENERGY_WIDTH = 4;
    public static final int ENERGY_HEIGHT = 70;

    /** The page that shows the terminal. */
    public static final int PAGE_TERMINAL = 0;
    /** The page that shows the module and upgrade slots, in the terminal's place. */
    public static final int PAGE_MODULES = 1;
    /** The page that shows the crafting grid, while the crafting upgrade is fitted. */
    public static final int PAGE_CRAFTING = 2;
    /** Where a page goes: the inside of the terminal's frame. */
    public static final int PAGE_X = SIDEBAR_WIDTH + 9;
    public static final int PAGE_Y = 9;
    public static final int PAGE_WIDTH = 236;
    public static final int PAGE_HEIGHT = 119;
    /** Slots per row on the modules page; a row wraps after this many. */
    public static final int SLOTS_PER_ROW = 12;
    /** The first slot's box (18 × 18; its item one pixel in) of each group on the modules page, and its label. */
    public static final int SLOTS_X = PAGE_X + (PAGE_WIDTH - SLOTS_PER_ROW * 18) / 2;
    public static final int UPGRADES_LABEL_Y = PAGE_Y + 4;
    public static final int UPGRADES_Y = PAGE_Y + 14;
    public static final int MODULES_LABEL_Y = UPGRADES_Y + 18 + 5;
    public static final int MODULES_Y = MODULES_LABEL_Y + 10;
    /** The crafting page: the grid's first box, the arrow (22 × 15) and the result's box, in the middle of the page. */
    public static final int GRID_X = PAGE_X + (PAGE_WIDTH - (3 * 18 + 8 + 22 + 8 + 18)) / 2;
    public static final int GRID_Y = PAGE_Y + (PAGE_HEIGHT - 3 * 18) / 2 + 4;
    public static final int GRID_LABEL_Y = GRID_Y - 11;
    public static final int ARROW_X = GRID_X + 3 * 18 + 8;
    public static final int ARROW_Y = GRID_Y + 18 + 1;
    public static final int ARROW_WIDTH = 22;
    public static final int ARROW_HEIGHT = 15;
    public static final int RESULT_X = ARROW_X + ARROW_WIDTH + 8;
    public static final int RESULT_Y = GRID_Y + 18;

    // The turtle inventory's slots in the menu: the largest tier's, so that the others' indices stay; a smaller
    // inventory's are followed by inactive ones.
    private static final int TURTLE_SLOTS = CarrierTier.MAX_INVENTORY_SIZE;
    private static final int PLAYER_SLOTS_END = TURTLE_SLOTS + 36;
    /** The burner's slot in the menu. */
    public static final int BURNER_SLOT = PLAYER_SLOTS_END;
    /** The first upgrade slot in the menu, then the module slots. */
    public static final int UPGRADE_SLOTS = BURNER_SLOT + 1;
    public static final int MODULE_SLOTS = UPGRADE_SLOTS + UpgradeSlots.MAX_SLOTS;
    private static final int PART_SLOTS_END = MODULE_SLOTS + TurtleModules.MAX_SLOTS;
    /** The left hand's slot in the menu, then the right hand's. */
    public static final int HAND_SLOTS = PART_SLOTS_END;
    /** The crafting grid's first slot in the menu, then its result. */
    public static final int GRID_SLOTS = HAND_SLOTS + HandsContainer.SIZE;
    public static final int RESULT_SLOT = GRID_SLOTS + CraftingGrid.SIZE;
    private static final int SLOTS_END = RESULT_SLOT + 1;

    private final ContainerData data;
    private final GridResult gridResult;
    private final CarrierTier tier;
    private final int inventoryWidth;
    private int page = PAGE_TERMINAL;

    private TurtleMenu(
        int id, Predicate<Player> canUse, ComputerFamily family, CarrierTier tier, @Nullable ServerComputer computer, @Nullable ComputerContainerData menuData,
        Inventory playerInventory, Container inventory, Container burner, Container upgrades, Container modules, Container hands,
        CraftingGrid grid, ContainerData data
    ) {
        super(ModRegistry.Menus.TURTLE.get(), id, canUse, family, computer, menuData);
        this.data = data;
        addDataSlots(data);

        // Turtle inventory
        this.tier = tier;
        inventoryWidth = tier.inventoryWidth();
        for (var slot = 0; slot < inventory.getContainerSize(); slot++) {
            addSlot(new Slot(inventory, slot, inventoryX(slot) + 1, inventoryY(slot) + 1));
        }
        var missing = new SimpleContainer(Math.max(1, TURTLE_SLOTS - inventory.getContainerSize()));
        for (var slot = inventory.getContainerSize(); slot < TURTLE_SLOTS; slot++) addSlot(new MissingSlot(missing));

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

        addSlot(new BurnerSlot(burner, SIDE_TAB_X + getGrowth(), BURNER_Y));

        var registries = playerInventory.player.level().registryAccess();
        for (var slot = 0; slot < UpgradeSlots.MAX_SLOTS; slot++) {
            addSlot(new PartSlot(
                upgrades, slot, slotX(slot), UPGRADES_Y + 1,
                i -> page == PAGE_MODULES && i < getUpgradeSlots(),
                x -> UpgradeDefinition.find(registries, x, CarrierKind.TURTLE) != null,
                PartSlot.UPGRADE_ICON
            ));
        }
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            addSlot(new PartSlot(
                modules, slot, slotX(slot), slotY(MODULES_Y, slot),
                i -> page == PAGE_MODULES && i < getModuleSlots(),
                x -> TurtleModules.moduleOf(registries, x) != null,
                PartSlot.MODULE_ICON
            ));
        }

        for (var slot = 0; slot < HandsContainer.SIZE; slot++) {
            addSlot(new HandSlot(hands, slot, SIDE_TAB_X + getGrowth(), HANDS_Y + slot * 18, this::hasHands));
        }

        for (var slot = 0; slot < CraftingGrid.SIZE; slot++) {
            addSlot(new GridSlot(grid, slot, GRID_X + 1 + slot % 3 * 18, GRID_Y + 1 + slot / 3 * 18, this::showsCrafting));
        }
        gridResult = new GridResult(grid, playerInventory.player);
        addSlot(gridResult.slot(RESULT_X + 1, RESULT_Y + 1, this::showsCrafting));
        gridResult.open();
    }

    /**
     * The box of a slot of the turtle's inventory: its rows of {@link #getInventoryWidth()} slots, in the middle of a
     * 4 × 4 beside the player's inventory; a wider one widens the window.
     *
     * @param slot The inventory slot.
     * @return The x of its box (18 × 18; its item one pixel in).
     */
    public int inventoryX(int slot) {
        return TURTLE_START_X + Math.max(0, 4 - inventoryWidth) * 9 + slot % inventoryWidth * 18;
    }

    /**
     * How much wider and taller the window is than the 4 × 4's: an inventory wider than 4 grows it by its extra
     * columns (Q10). The side tab moves right by it.
     *
     * @return The growth in pixels.
     */
    public int getGrowth() {
        return Math.max(0, inventoryWidth - 4) * 18;
    }

    /**
     * The turtle's tier.
     *
     * @return Its tier.
     */
    public CarrierTier getTier() {
        return tier;
    }

    /**
     * The box of a slot of the turtle's inventory.
     *
     * @param slot The inventory slot.
     * @return The y of its box.
     * @see #inventoryX(int)
     */
    public int inventoryY(int slot) {
        return PLAYER_START_Y + slot / inventoryWidth * 18;
    }

    /**
     * The slots per row of the turtle's inventory.
     *
     * @return The width.
     */
    public int getInventoryWidth() {
        return inventoryWidth;
    }

    /**
     * The slots of the turtle's inventory.
     *
     * @return The number of slots.
     */
    public int getInventorySize() {
        return inventoryWidth * inventoryWidth;
    }

    /** The x of a slot's item on the modules page. */
    public static int slotX(int slot) {
        return SLOTS_X + 1 + slot % SLOTS_PER_ROW * 18;
    }

    /** The y of a slot's item on the modules page, in the group whose first box is at {@code top}. */
    public static int slotY(int top, int slot) {
        return top + 1 + slot / SLOTS_PER_ROW * 18;
    }

    public static TurtleMenu ofBrain(int id, Inventory player, TurtleBrain turtle) {
        return new TurtleMenu(
            // Laziness in turtle.getOwner() is important here!
            id, p -> turtle.getOwner().stillValid(p), turtle.getFamily(), turtle.getTier(), turtle.getOwner().createServerComputer(), null,
            player, turtle.getInventory(), new BurnerContainer(turtle.getBurner()), new UpgradeSlotsContainer(turtle.getUpgradeSlots()),
            new ModuleSlotsContainer(turtle), new HandsContainer(turtle), turtle.getCrafting().grid(), new TurtleMenuData(turtle)
        );
    }

    public static TurtleMenu ofMenuData(int id, Inventory player, ComputerContainerData data) {
        // The tier comes with the turtle's item the menu shows.
        var tier = data.displayStack().getItem() instanceof TurtleItem item ? item.getTier() : CarrierTier.of(data.family());
        return new TurtleMenu(
            id, x -> true, data.family(), tier, null, data,
            player, new SimpleContainer(tier.inventorySize()), new SimpleContainer(1),
            new SimpleContainer(UpgradeSlots.MAX_SLOTS), new SimpleContainer(TurtleModules.MAX_SLOTS),
            new SimpleContainer(HandsContainer.SIZE), new CraftingGrid(), new SimpleContainerData(TurtleMenuData.COUNT)
        );
    }

    /**
     * The page shown, {@link #PAGE_TERMINAL}, {@link #PAGE_MODULES} or {@link #PAGE_CRAFTING}. The client tells the
     * server through {@link #clickMenuButton}, as the slots of a page work only while it is shown.
     *
     * @return The page.
     */
    public int getPage() {
        return page;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id != PAGE_TERMINAL && id != PAGE_MODULES && id != PAGE_CRAFTING) return false;
        page = id;
        return true;
    }

    /** How many upgrade slots the turtle has. */
    public int getUpgradeSlots() {
        return data.get(TurtleMenuData.UPGRADE_SLOTS);
    }

    /** How many module slots the turtle has, with filled ones a lower count left over. */
    public int getModuleSlots() {
        return data.get(TurtleMenuData.MODULE_SLOTS);
    }

    /** Whether the turtle has hands, so that the hands' slots are shown. */
    public boolean hasHands() {
        return data.get(TurtleMenuData.HANDS) != 0;
    }

    /** Whether the turtle has the crafting upgrade, so that the crafting page can be shown. */
    public boolean hasCrafting() {
        return data.get(TurtleMenuData.CRAFTING) != 0;
    }

    private boolean showsCrafting() {
        return page == PAGE_CRAFTING && hasCrafting();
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
     * Whether a tank module feeds the burner.
     *
     * @return Whether one does.
     */
    public boolean isFed() {
        return data.get(TurtleMenuData.FEEDER) != 0;
    }

    private ItemStack tryItemMerge(Player player, int slotNum, int firstSlot, int lastSlot, boolean reverse) {
        return tryItemMerge(player, slotNum, firstSlot, firstSlot, firstSlot, lastSlot, reverse);
    }

    /** Move a slot's stack into the slots from {@code preferredFirst} first, as far as they take it. */
    private ItemStack tryItemMerge(Player player, int slotNum, int preferredFirst, int preferredLast, int firstSlot, int lastSlot) {
        return tryItemMerge(player, slotNum, preferredFirst, preferredLast, firstSlot, lastSlot, false);
    }

    private ItemStack tryItemMerge(
        Player player, int slotNum, int preferredFirst, int preferredLast, int firstSlot, int lastSlot, boolean reverse
    ) {
        var slot = slots.get(slotNum);
        var originalStack = ItemStack.EMPTY;
        if (slot != null && slot.hasItem()) {
            var clickedStack = slot.getItem();
            originalStack = clickedStack.copy();
            var moved = preferredFirst < preferredLast && moveItemStackTo(clickedStack, preferredFirst, preferredLast, false);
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
    public void clicked(int slotNum, int button, ClickType type, Player player) {
        // A hidden slot cannot be clicked, whatever a client sends.
        if (slotNum >= 0 && slotNum < slots.size() && !slots.get(slotNum).isActive()) return;
        super.clicked(slotNum, button, type, player);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !gridResult.isResult(slot.container) && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        gridResult.close();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotNum) {
        if (slotNum == RESULT_SLOT) {
            return quickCraft(player);
        } else if (slotNum >= 0 && slotNum < TURTLE_SLOTS || slotNum >= BURNER_SLOT && slotNum < SLOTS_END) {
            return tryItemMerge(player, slotNum, TURTLE_SLOTS, PLAYER_SLOTS_END, true);
        } else if (slotNum >= TURTLE_SLOTS && slotNum < PLAYER_SLOTS_END) {
            return switch (page) {
                // Upgrades and modules go into their slots first, then into the turtle's inventory.
                case PAGE_MODULES -> tryItemMerge(player, slotNum, UPGRADE_SLOTS, PART_SLOTS_END, 0, TURTLE_SLOTS);
                case PAGE_CRAFTING -> tryItemMerge(player, slotNum, GRID_SLOTS, RESULT_SLOT, 0, TURTLE_SLOTS);
                // Fuel and energy items go into the burner first.
                default -> tryItemMerge(player, slotNum, BURNER_SLOT, BURNER_SLOT + 1, 0, TURTLE_SLOTS);
            };
        }
        return ItemStack.EMPTY;
    }

    /** Shift-click on the result: craft once into the player's inventory, as a crafting table does (it repeats). */
    private ItemStack quickCraft(Player player) {
        var slot = slots.get(RESULT_SLOT);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        var stack = slot.getItem();
        var original = stack.copy();
        stack.getItem().onCraftedBy(stack, player.level(), player);
        if (!moveItemStackTo(stack, TURTLE_SLOTS, PLAYER_SLOTS_END, true)) return ItemStack.EMPTY;
        slot.onQuickCraft(stack, original);

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return original;
    }

    /** A slot a smaller turtle inventory does not have: never shown, never filled. */
    private static final class MissingSlot extends Slot {
        MissingSlot(Container container) {
            super(container, 0, 0, 0);
        }

        @Override
        public boolean isActive() {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
