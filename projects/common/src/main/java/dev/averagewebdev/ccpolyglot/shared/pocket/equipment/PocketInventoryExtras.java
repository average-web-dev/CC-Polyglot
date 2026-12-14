// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.shared.computer.menu.ComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/**
 * Opening a shulker box equipped on a pocket computer for the player carrying it.
 *
 * @cc.module pocket_equipment.inventory
 */
public final class PocketInventoryExtras {
    private final EquippedItem item;
    private final PocketEquipmentCarrier carrier;

    public PocketInventoryExtras(EquippedItem item, PocketEquipmentCarrier carrier) {
        this.item = item;
        this.carrier = carrier;
    }

    /**
     * Open the equipped box's inventory on the screen of the player carrying the pocket computer, as a placed box's.
     * Moving items in and out changes the equipped box at once. The pocket computer stays where it is in the player's
     * inventory while the box is open, and the box closes when the pocket computer leaves the inventory or the box is
     * unequipped.
     * <p>
     * A pocket computer's own screen is closed for it; any other open screen (a chest, a crafting table) makes it fail.
     *
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} if no player carries the pocket computer (on a lectern,
     *                         dropped), {@code EBUSY} if the player has another screen open, {@code ENOTSUP} if the
     *                         equipped item is not a shulker box.
     */
    @ScriptFunction(mainThread = true)
    public void openInventory() throws ScriptException {
        var menu = menu();
        holder().entity().openMenu(menu);
    }

    /**
     * The checks of {@link #openInventory}, and the menu it opens.
     *
     * @return The menu, for the player carrying the pocket computer.
     * @throws ScriptException As {@link #openInventory}.
     */
    public MenuProvider menu() throws ScriptException {
        var brain = brain();
        var holder = holder();
        var player = holder.entity();

        var stack = item.reference().get();
        if (!(stack.getItem() instanceof BlockItem block && block.getBlock() instanceof ShulkerBoxBlock)) {
            throw error(ScriptError.Kind.UNSUPPORTED, "ENOTSUP", "operation not supported, only a shulker box can be opened");
        }

        var open = player.containerMenu;
        if (open != player.inventoryMenu && !(open instanceof ComputerMenu menu && menu.getComputer() == brain.computer())) {
            throw error(ScriptError.Kind.STATE, "EBUSY", "resource busy or locked, the player has another screen open");
        }

        var box = new PocketInventoryMenu.EquippedBox(item, brain.computer(), player, holder.slot());
        return new SimpleMenuProvider((id, inventory, p) -> new PocketInventoryMenu(id, inventory, box), stack.getHoverName());
    }

    private PocketHolder.PlayerHolder holder() throws ScriptException {
        if (!(brain().holder() instanceof PocketHolder.PlayerHolder holder) || !holder.entity().isAlive()) {
            throw ScriptError.state(PocketAPI.NO_PLAYER, "Cannot find player").exception();
        }
        return holder;
    }

    private PocketBrain brain() throws ScriptException {
        return switch (carrier.pocket()) {
            case PocketBrain brain -> brain;
            case PocketBrain.Slot slot -> slot.brain();
            default -> throw new ScriptException("Cannot find the pocket computer");
        };
    }

    private static ScriptException error(ScriptError.Kind kind, String code, String message) {
        return ScriptError.of(kind, code, code + ": " + message).exception();
    }
}
