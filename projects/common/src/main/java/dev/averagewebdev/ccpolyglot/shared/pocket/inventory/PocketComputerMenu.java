// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.inventory;

import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.AbstractComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.network.container.ComputerContainerData;
import dev.averagewebdev.ccpolyglot.shared.network.container.ContainerData;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.shared.upgrade.PartSlot;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlots;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlotsContainer;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.CraftingGrid;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.GridResult;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.GridSlot;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * The menu of a pocket computer held in the main hand: the terminal, and pages with its upgrade and module slots or its
 * crafting grid, each with the player's inventory, in the terminal's place (#97). The pocket computer's own inventory
 * slot is locked while the menu is open. Held in the offhand or read on a lectern, a pocket computer has no such pages.
 */
public final class PocketComputerMenu extends AbstractComputerMenu {
    /** The page that shows the terminal. */
    public static final int PAGE_TERMINAL = 0;
    /** The page that shows the upgrade and module slots and the player's inventory, in the terminal's place. */
    public static final int PAGE_MODULES = 1;
    /** The page that shows the crafting grid and the player's inventory, while the crafting upgrade is fitted. */
    public static final int PAGE_CRAFTING = 2;

    /** The computer's frame around the terminal, and so around the page. */
    public static final int FRAME = 12;
    /** Where the page goes: the inside of the frame. */
    public static final int PAGE_X = SIDEBAR_WIDTH + FRAME;
    public static final int PAGE_Y = FRAME;
    /** Slots per row on the page, as many as the player's inventory has. */
    public static final int SLOTS_PER_ROW = 9;
    private static final int SLOT_SIZE = 18;
    private static final int PADDING = 4;
    private static final int LABEL_HEIGHT = 10;
    private static final int GAP = 4;
    // Room for every module slot a pocket computer can have, so the slots never move.
    private static final int MODULE_ROWS = (PocketBrain.MAX_MODULES + SLOTS_PER_ROW - 1) / SLOTS_PER_ROW;
    /** The page's size; the frame grows to it when the terminal is smaller. */
    public static final int PAGE_WIDTH = SLOTS_PER_ROW * SLOT_SIZE + PADDING * 2;
    /** The first slot's box (18 × 18; its item one pixel in) of each group on the page, and its label. */
    public static final int SLOTS_X = PAGE_X + PADDING;
    public static final int UPGRADES_LABEL_Y = PAGE_Y + 3;
    public static final int UPGRADES_Y = PAGE_Y + 3 + LABEL_HEIGHT;
    public static final int MODULES_LABEL_Y = UPGRADES_Y + SLOT_SIZE + GAP;
    public static final int MODULES_Y = MODULES_LABEL_Y + LABEL_HEIGHT;
    public static final int INVENTORY_Y = MODULES_Y + MODULE_ROWS * SLOT_SIZE + GAP;
    public static final int HOTBAR_Y = INVENTORY_Y + 3 * SLOT_SIZE + GAP;
    public static final int PAGE_HEIGHT = HOTBAR_Y + SLOT_SIZE + PADDING - PAGE_Y;
    /** The crafting page: the grid's first box, the arrow and the result's box, in the middle above the inventory. */
    public static final int GRID_X = PAGE_X + (PAGE_WIDTH - (3 * SLOT_SIZE + 8 + 22 + 8 + SLOT_SIZE)) / 2;
    public static final int GRID_Y = UPGRADES_Y + (INVENTORY_Y - GAP - UPGRADES_Y - 3 * SLOT_SIZE) / 2;
    public static final int GRID_LABEL_Y = GRID_Y - 11;
    public static final int ARROW_X = GRID_X + 3 * SLOT_SIZE + 8;
    public static final int ARROW_Y = GRID_Y + SLOT_SIZE + 1;
    public static final int ARROW_WIDTH = 22;
    public static final int ARROW_HEIGHT = 15;
    public static final int RESULT_X = ARROW_X + ARROW_WIDTH + 8;
    public static final int RESULT_Y = GRID_Y + SLOT_SIZE;

    private static final int HOTBAR_SLOTS = 27;
    private static final int PLAYER_SLOTS = HOTBAR_SLOTS + 9;
    /** The first upgrade slot in the menu, then the module slots. */
    public static final int UPGRADE_SLOTS = PLAYER_SLOTS;
    public static final int MODULE_SLOTS = UPGRADE_SLOTS + UpgradeSlots.MAX_SLOTS;
    private static final int PART_SLOTS_END = MODULE_SLOTS + PocketBrain.MAX_MODULES;
    /** The crafting grid's first slot in the menu, then its result. */
    public static final int GRID_SLOTS = PART_SLOTS_END;
    public static final int RESULT_SLOT = GRID_SLOTS + CraftingGrid.SIZE;
    private static final int SLOTS_END = RESULT_SLOT + 1;

    private static final int DATA_UPGRADE_SLOTS = 0;
    private static final int DATA_MODULE_SLOTS = 1;
    private static final int DATA_CRAFTING = 2;
    private static final int DATA_COUNT = 3;

    private final net.minecraft.world.inventory.ContainerData data;
    private final CarrierTier tier;
    private final int pocketSlot;
    private final @Nullable Slot lockedSlot;
    private final GridResult gridResult;
    private int page = PAGE_TERMINAL;

    private PocketComputerMenu(
        int id, Predicate<Player> canUse, ComputerFamily family, CarrierTier tier, @Nullable ServerComputer computer, @Nullable ComputerContainerData menuData,
        Inventory player, int pocketSlot, Container upgrades, Container modules, CraftingGrid grid,
        net.minecraft.world.inventory.ContainerData data
    ) {
        super(ModRegistry.Menus.POCKET_COMPUTER.get(), id, canUse, family, computer, menuData);
        this.data = data;
        this.tier = tier;
        this.pocketSlot = pocketSlot;
        addDataSlots(data);

        for (var y = 0; y < 3; y++) {
            for (var x = 0; x < SLOTS_PER_ROW; x++) {
                addSlot(new PageSlot(player, x + y * 9 + 9, slotX(x), INVENTORY_Y + 1 + y * SLOT_SIZE));
            }
        }
        for (var x = 0; x < SLOTS_PER_ROW; x++) addSlot(new PageSlot(player, x, slotX(x), HOTBAR_Y + 1));
        lockedSlot = slots.stream()
            .filter(slot -> slot.container == player && slot.getContainerSlot() == pocketSlot)
            .findFirst().orElse(null);

        var registries = player.player.level().registryAccess();
        for (var slot = 0; slot < UpgradeSlots.MAX_SLOTS; slot++) {
            addSlot(new PartSlot(
                upgrades, slot, slotX(slot), slotY(UPGRADES_Y, slot),
                i -> page == PAGE_MODULES && i < getUpgradeSlots(),
                x -> UpgradeDefinition.find(registries, x, CarrierKind.POCKET) != null,
                PartSlot.UPGRADE_ICON
            ));
        }
        for (var slot = 0; slot < PocketBrain.MAX_MODULES; slot++) {
            addSlot(new PartSlot(
                modules, slot, slotX(slot), slotY(MODULES_Y, slot),
                i -> page == PAGE_MODULES && i < getModuleSlots(),
                x -> PocketUpgrades.instance().get(registries, x) != null,
                PartSlot.MODULE_ICON
            ));
        }
        for (var slot = 0; slot < CraftingGrid.SIZE; slot++) {
            addSlot(new GridSlot(grid, slot, GRID_X + 1 + slot % 3 * SLOT_SIZE, GRID_Y + 1 + slot / 3 * SLOT_SIZE, this::showsCrafting));
        }
        gridResult = new GridResult(grid, player.player);
        addSlot(gridResult.slot(RESULT_X + 1, RESULT_Y + 1, this::showsCrafting));
        gridResult.open();
    }

    /**
     * The menu of a pocket computer in the player's main hand.
     *
     * @param id         The menu's id.
     * @param player     The player's inventory.
     * @param canUse     Whether the player may still use it.
     * @param brain      The pocket computer.
     * @param pocketSlot The pocket computer's slot in the player's inventory.
     * @return The menu.
     */
    public static PocketComputerMenu ofBrain(int id, Inventory player, Predicate<Player> canUse, PocketBrain brain, int pocketSlot) {
        return new PocketComputerMenu(
            id, canUse, brain.computer().getFamily(), brain.tier(), brain.computer(), null, player, pocketSlot,
            new UpgradeSlotsContainer(brain.upgrades()), new PocketModulesContainer(brain), brain.crafting().grid(), new Counts(brain)
        );
    }

    public static PocketComputerMenu ofMenuData(int id, Inventory player, Data data) {
        return new PocketComputerMenu(
            id, x -> true, data.computer().family(), tierOf(data), null, data.computer(), player, data.pocketSlot(),
            new SimpleContainer(UpgradeSlots.MAX_SLOTS), new SimpleContainer(PocketBrain.MAX_MODULES), new CraftingGrid(),
            new SimpleContainerData(DATA_COUNT)
        );
    }

    private static CarrierTier tierOf(Data data) {
        return data.computer().displayStack().getItem() instanceof PocketComputerItem pocket ? pocket.getTier() : CarrierTier.of(data.computer().family());
    }

    /** The x of a slot's item in a group on the page. */
    public static int slotX(int slot) {
        return SLOTS_X + 1 + slot % SLOTS_PER_ROW * SLOT_SIZE;
    }

    /** The y of a slot's item in the group whose first box is at {@code top}. */
    public static int slotY(int top, int slot) {
        return top + 1 + slot / SLOTS_PER_ROW * SLOT_SIZE;
    }

    /**
     * The pocket computer's tier.
     *
     * @return Its tier.
     */
    public CarrierTier getTier() {
        return tier;
    }

    /**
     * The page shown, {@link #PAGE_TERMINAL}, {@link #PAGE_MODULES} or {@link #PAGE_CRAFTING}. The client tells the server through
     * {@link #clickMenuButton}, as the slots work only while their page is shown.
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

    /** How many upgrade slots the pocket computer has. */
    public int getUpgradeSlots() {
        return data.get(DATA_UPGRADE_SLOTS);
    }

    /** How many module slots the pocket computer has, with filled ones a lower count left over. */
    public int getModuleSlots() {
        return data.get(DATA_MODULE_SLOTS);
    }

    /** Whether the pocket computer has the crafting upgrade, so that the crafting page can be shown. */
    public boolean hasCrafting() {
        return data.get(DATA_CRAFTING) != 0;
    }

    private boolean showsCrafting() {
        return page == PAGE_CRAFTING && hasCrafting();
    }

    private boolean showsInventory() {
        return page == PAGE_MODULES || showsCrafting();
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
    public void clicked(int slotNum, int button, ClickType type, Player player) {
        // A hidden slot cannot be clicked, whatever a client sends, and the pocket computer itself stays where it is.
        if (slotNum >= 0 && slotNum < slots.size() && (!slots.get(slotNum).isActive() || slots.get(slotNum) == lockedSlot)) return;
        // A number key swaps the hovered slot with that hotbar slot.
        if (type == ClickType.SWAP && button == pocketSlot) return;
        if (type == ClickType.PICKUP_ALL && getCarried().getItem() instanceof PocketComputerItem) return;
        super.clicked(slotNum, button, type, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotNum) {
        if (slotNum < 0 || slotNum >= SLOTS_END) return ItemStack.EMPTY;
        if (slotNum == RESULT_SLOT) return quickCraft(player);
        var slot = slots.get(slotNum);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved;
        if (slotNum >= UPGRADE_SLOTS) {
            moved = moveItemStackTo(stack, 0, PLAYER_SLOTS, true);
        } else {
            // Upgrades and modules, or on the crafting page ingredients, go into their slots first, then between the
            // inventory and the hotbar.
            moved = page == PAGE_CRAFTING
                ? moveItemStackTo(stack, GRID_SLOTS, RESULT_SLOT, false)
                : moveItemStackTo(stack, UPGRADE_SLOTS, PART_SLOTS_END, false);
            if (!stack.isEmpty()) {
                moved |= slotNum < HOTBAR_SLOTS
                    ? moveItemStackTo(stack, HOTBAR_SLOTS, PLAYER_SLOTS, false)
                    : moveItemStackTo(stack, 0, HOTBAR_SLOTS, false);
            }
        }
        if (!moved) return ItemStack.EMPTY;

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return original;
    }

    /** Shift-click on the result: craft once into the player's inventory, as a crafting table does (it repeats). */
    private ItemStack quickCraft(Player player) {
        var slot = slots.get(RESULT_SLOT);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        var stack = slot.getItem();
        var original = stack.copy();
        stack.getItem().onCraftedBy(stack, player.level(), player);
        if (!moveItemStackTo(stack, 0, PLAYER_SLOTS, true)) return ItemStack.EMPTY;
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

    /** A slot of the player's inventory, shown with the page. */
    private final class PageSlot extends Slot {
        PageSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean isActive() {
            return showsInventory();
        }
    }

    /** The slot counts of a pocket computer, as the client's page needs them. */
    private record Counts(PocketBrain brain) implements net.minecraft.world.inventory.ContainerData {
        @Override
        public int get(int index) {
            return switch (index) {
                case DATA_UPGRADE_SLOTS -> brain.upgrades().size();
                case DATA_MODULE_SLOTS -> Math.max(brain.moduleSlots(), brain.usedModuleSlots());
                case DATA_CRAFTING -> brain.crafting().present() ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return DATA_COUNT;
        }
    }

    /**
     * What the client needs to open the menu.
     *
     * @param computer   The computer's terminal and family.
     * @param pocketSlot The pocket computer's slot in the player's inventory, which is locked.
     */
    public record Data(ComputerContainerData computer, int pocketSlot) implements ContainerData {
        public static final StreamCodec<RegistryFriendlyByteBuf, Data> STREAM_CODEC = StreamCodec.composite(
            ComputerContainerData.STREAM_CODEC, Data::computer,
            ByteBufCodecs.VAR_INT, Data::pocketSlot,
            Data::new
        );

        @Override
        public void toBytes(RegistryFriendlyByteBuf buf) {
            STREAM_CODEC.encode(buf, this);
        }
    }
}
