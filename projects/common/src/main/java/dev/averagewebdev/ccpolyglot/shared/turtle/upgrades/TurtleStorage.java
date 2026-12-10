// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleUpgradeType;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.AbstractInventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A storage item (a shulker box) on a side of a turtle: the {@link TurtleStoragePeripheral} moves items between it and the turtle.
 * The item's contents live in the upgrade data, so they come back with the item when it is unequipped or the turtle is
 * broken.
 */
public final class TurtleStorage extends AbstractTurtleUpgrade {
    public static final String ADJECTIVE = "upgrade.cc_polyglot.storage.adjective";

    /** The items with a storage upgrade: every shulker box. */
    public static final List<Item> SHULKER_BOXES = List.of(
        Items.SHULKER_BOX,
        Items.WHITE_SHULKER_BOX, Items.ORANGE_SHULKER_BOX, Items.MAGENTA_SHULKER_BOX, Items.LIGHT_BLUE_SHULKER_BOX,
        Items.YELLOW_SHULKER_BOX, Items.LIME_SHULKER_BOX, Items.PINK_SHULKER_BOX, Items.GRAY_SHULKER_BOX,
        Items.LIGHT_GRAY_SHULKER_BOX, Items.CYAN_SHULKER_BOX, Items.PURPLE_SHULKER_BOX, Items.BLUE_SHULKER_BOX,
        Items.BROWN_SHULKER_BOX, Items.GREEN_SHULKER_BOX, Items.RED_SHULKER_BOX, Items.BLACK_SHULKER_BOX
    );

    public TurtleStorage(ItemStack stack) {
        super(TurtleUpgradeType.PERIPHERAL, ADJECTIVE, stack);
    }

    /**
     * Whether an upgrade is a storage upgrade. They are equipped by the turtle (or in its upgrade slots) only: there
     * is no crafting recipe, so that a full shulker box is not crafted into a turtle by accident.
     *
     * @param upgrade The upgrade.
     * @return Whether it is a {@link TurtleStorage}.
     */
    public static boolean isStorage(ITurtleUpgrade upgrade) {
        return upgrade instanceof TurtleStorage;
    }

    @Override
    public IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        return new TurtleStoragePeripheral(turtle, side);
    }

    // Any box of this colour may be equipped (a filled or renamed one); its components are the upgrade data.
    @Override
    public boolean isItemSuitable(ItemStack stack) {
        return true;
    }

    @Override
    public DataComponentPatch getUpgradeData(ItemStack stack) {
        return stack.getComponentsPatch();
    }

    @Override
    public ItemStack getUpgradeItem(DataComponentPatch upgradeData) {
        var item = getCraftingItem().copy();
        item.applyComponents(upgradeData);
        return item;
    }

    @Override
    public UpgradeType<TurtleStorage> getType() {
        return ModRegistry.TurtleUpgradeTypes.STORAGE.get();
    }

    /**
     * A shulker box equipped on a turtle. It has the methods of an {@code inventory}, except that
     * {@link #pushItems} and {@link #pullItems} move items between the box and the turtle's own inventory instead of
     * taking the name of another inventory. Slots are numbered from 1, as in the turtle and any {@code inventory}.
     * <p>
     * Equip a shulker box with {@code turtle.equipLeft()} / {@code turtle.equipRight()}; it keeps its contents when it
     * is unequipped again.
     *
     * @cc.module turtle_storage
     */
    public static final class TurtleStoragePeripheral implements IPeripheral {
        /** The type of the peripheral. */
        public static final String TYPE = "turtle_storage";

        private final ITurtleAccess turtle;
        private final TurtleSide side;

        private TurtleStoragePeripheral(ITurtleAccess turtle, TurtleSide side) {
            this.turtle = turtle;
            this.side = side;
        }

        private PlatformHelper.ItemReference getItem() throws ScriptException {
            var upgrade = turtle.getUpgrade(side);
            if (!(upgrade instanceof TurtleStorage storage)) throw new ScriptException("Upgrade is not equipped");

            return new PlatformHelper.ItemReference() {
                private ItemStack stack = storage.getUpgradeItem(turtle.getUpgradeData(side));

                @Override
                public ItemStack get() {
                    return stack;
                }

                @Override
                public void set(ItemStack stack) {
                    this.stack = stack;
                    turtle.setUpgradeData(side, storage.getUpgradeData(stack));
                }
            };
        }

        private static ItemContainer getContainer(PlatformHelper.ItemReference item) throws ScriptException {
            var container = PlatformHelper.get().getContainer(item);
            if (container == null) throw new ScriptException("Upgrade is not a container");
            return container;
        }

        @Override
        public String getType() {
            return TYPE;
        }

        /**
         * Get the size of this inventory.
         *
         * @return The number of slots in this inventory.
         */
        @ScriptFunction(mainThread = true)
        public int size() throws ScriptException {
            return InventoryMethods.INSTANCE.size(getContainer(getItem()));
        }

        /**
         * List all items in this inventory, keyed by (1-based) slot number, with an entry only for the non-empty
         * slots. The entries have the same shape as an {@code inventory}'s {@code list()}.
         *
         * @return Basic information about all items in this inventory.
         * @throws ScriptException If the upgrade is no longer equipped.
         * @cc-r.return Record<number, ItemBasicDetail>
         */
        @ScriptFunction(mainThread = true)
        public Map<Integer, Map<String, ?>> list() throws ScriptException {
            return InventoryMethods.INSTANCE.list(getContainer(getItem()));
        }

        /**
         * Get detailed information about an item.
         *
         * @param slot The slot to get information about.
         * @return Information about the item in this slot, or {@code null} if it is empty.
         * @throws ScriptException If the slot is out of range.
         * @cc-r.return ItemDetail | null
         */
        @Nullable
        @ScriptFunction(mainThread = true)
        public Map<?, ?> getItemDetail(int slot) throws ScriptException {
            return InventoryMethods.INSTANCE.getItemDetail(getContainer(getItem()), slot);
        }

        /**
         * Move items from this box into the turtle's inventory.
         *
         * @param fromSlot The slot of the box to move items from.
         * @param limit    The maximum number of items to move. Defaults to the current stack limit.
         * @param toSlot   The turtle's slot to move to. If not given, the items go into any slot.
         * @return The number of items moved, {@code 0} when nothing moved (an empty slot, no room).
         * @throws ScriptException If either slot is out of range.
         */
        @ScriptFunction(mainThread = true)
        public int pushItems(int fromSlot, Optional<Integer> limit, Optional<Integer> toSlot) throws ScriptException {
            var item = getItem();
            return moveAndUpdate(item, getContainer(item), fromSlot, turtleInventory(), toSlot, limit);
        }

        /**
         * Move items from the turtle's inventory into this box. A shulker box does not take another shulker box.
         *
         * @param fromSlot The turtle's slot to move items from. Defaults to its selected slot.
         * @param limit    The maximum number of items to move. Defaults to the current stack limit.
         * @param toSlot   The slot of the box to move to. If not given, the items go into any slot.
         * @return The number of items moved, {@code 0} when nothing moved (an empty slot, no room).
         * @throws ScriptException If either slot is out of range.
         */
        @ScriptFunction(mainThread = true)
        public int pullItems(Optional<Integer> fromSlot, Optional<Integer> limit, Optional<Integer> toSlot) throws ScriptException {
            var item = getItem();
            return moveAndUpdate(item, turtleInventory(), fromSlot.orElse(turtle.getSelectedSlot() + 1), getContainer(item), toSlot, limit);
        }

        private ItemContainer turtleInventory() {
            return PlatformHelper.get().wrapContainer(turtle.getInventory());
        }

        private static int moveAndUpdate(
            PlatformHelper.ItemReference item, ItemContainer from, int fromSlot, ItemContainer to,
            Optional<Integer> toSlot, Optional<Integer> limit
        ) throws ScriptException {
            var moved = AbstractInventoryMethods.move(from, fromSlot, to, toSlot, limit);
            // NeoForge changes the item in place, Fabric replaces it: store whatever it is now.
            if (moved > 0) item.set(item.get());
            return moved;
        }

        @Override
        public boolean equals(@Nullable IPeripheral other) {
            return other instanceof TurtleStoragePeripheral o && turtle == o.turtle && side == o.side;
        }

        @Override
        public Object getTarget() {
            return turtle;
        }
    }

    private static final class InventoryMethods extends AbstractInventoryMethods<ItemContainer> {
        private static final InventoryMethods INSTANCE = new InventoryMethods();

        @Override
        protected ItemContainer getContainer(ItemContainer inventory) {
            return inventory;
        }

        @Override
        protected @Nullable ItemContainer getContainer(IPeripheral peripheral) {
            return null;
        }
    }
}
