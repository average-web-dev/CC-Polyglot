// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketServerComputer;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * The menu over a shulker box equipped on a pocket computer ({@link PocketInventoryExtras#openInventory}), shown as a
 * placed box's.
 * <p>
 * Its slots read and write the equipped item itself on every access, so nothing is copied into the menu. The pocket
 * computer's slot in the player's inventory is locked meanwhile (no click, swap or drop takes it), and the menu closes
 * when the pocket computer leaves that slot or the box is no longer equipped.
 */
public final class PocketInventoryMenu extends ShulkerBoxMenu {
    private final int pocketSlot;
    private final @Nullable Slot lockedSlot;

    PocketInventoryMenu(int id, Inventory inventory, EquippedBox box) {
        super(id, inventory, box);
        pocketSlot = box.pocketSlot;
        lockedSlot = slots.stream()
            .filter(slot -> slot.container == inventory && slot.getContainerSlot() == pocketSlot)
            .findFirst().orElse(null);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < slots.size() && slots.get(slotId) == lockedSlot) return;
        // A number key (or the offhand key) swaps the hovered slot with that inventory slot.
        if (clickType == ClickType.SWAP && button == pocketSlot) return;
        if (clickType == ClickType.PICKUP_ALL && getCarried().getItem() instanceof PocketComputerItem) return;
        super.clicked(slotId, button, clickType, player);
    }

    /**
     * The box's slots as a container over the equipped item. Menus change the stacks it hands out in place and then
     * call {@link #setChanged}, so it keeps them and writes them back on every change; it reads them again only when
     * the equipped item's contents changed elsewhere (a script moving items).
     */
    static final class EquippedBox implements Container {
        private final EquippedItem item;
        private final PocketServerComputer computer;
        private final Player player;
        private final int pocketSlot;

        private NonNullList<ItemStack> items = NonNullList.withSize(ShulkerBoxBlockEntity.CONTAINER_SIZE, ItemStack.EMPTY);
        private @Nullable ItemContainerContents seen;

        EquippedBox(EquippedItem item, PocketServerComputer computer, Player player, int pocketSlot) {
            this.item = item;
            this.computer = computer;
            this.player = player;
            this.pocketSlot = pocketSlot;
        }

        /** Read the contents again if the equipped item's changed. Returns false when it is no longer equipped. */
        private boolean refresh() {
            ItemStack stack;
            try {
                stack = item.reference().get();
            } catch (ScriptException e) {
                return false;
            }
            var contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
            if (!contents.equals(seen)) {
                items = NonNullList.withSize(ShulkerBoxBlockEntity.CONTAINER_SIZE, ItemStack.EMPTY);
                contents.copyInto(items);
                seen = contents;
            }
            return true;
        }

        private void write() {
            try {
                var reference = item.reference();
                var stack = reference.get();
                var contents = ItemContainerContents.fromItems(items);
                stack.set(DataComponents.CONTAINER, contents);
                reference.set(stack);
                seen = contents;
            } catch (ScriptException e) {
                // No longer equipped: the menu closes on its next check.
            }
        }

        @Override
        public int getContainerSize() {
            return ShulkerBoxBlockEntity.CONTAINER_SIZE;
        }

        @Override
        public boolean isEmpty() {
            return !refresh() || items.stream().allMatch(ItemStack::isEmpty);
        }

        @Override
        public ItemStack getItem(int slot) {
            return refresh() ? items.get(slot) : ItemStack.EMPTY;
        }

        @Override
        public ItemStack removeItem(int slot, int count) {
            if (!refresh()) return ItemStack.EMPTY;
            var removed = ContainerHelper.removeItem(items, slot, count);
            if (!removed.isEmpty()) write();
            return removed;
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            if (!refresh()) return ItemStack.EMPTY;
            var removed = ContainerHelper.takeItem(items, slot);
            if (!removed.isEmpty()) write();
            return removed;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (!refresh()) return;
            items.set(slot, stack);
            write();
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return stack.getItem().canFitInsideContainerItems();
        }

        @Override
        public void setChanged() {
            // A stack changed in place: store it, unless the item is no longer equipped or changed elsewhere meanwhile
            // (then the next access reads it again rather than overwrite it).
            ItemStack stack;
            try {
                stack = item.reference().get();
            } catch (ScriptException e) {
                return;
            }
            if (stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).equals(seen)) write();
        }

        @Override
        public boolean stillValid(Player player) {
            return player == this.player && player.isAlive() && refresh()
                && PocketComputerItem.isServerComputer(computer, player.getInventory().getItem(pocketSlot));
        }

        @Override
        public void clearContent() {
            if (!refresh()) return;
            items.clear();
            write();
        }
    }
}
