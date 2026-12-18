// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.player;

import dev.averagewebdev.ccpolyglot.api.detail.BlockReference;
import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.details.BlockDetails;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemDetail;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PlayerAPI;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PlayerAccessLevel;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketTarget;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.CraftingGrid;
import dev.averagewebdev.ccpolyglot.shared.util.InventoryUtil;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * What a pocket computer may do with the player carrying it (#104 P5): never another player, nothing on a lectern or
 * dropped (E11).
 * <p>
 * Reading their items and what they look at needs only the server's {@code pocket.player_access} not to be
 * {@code off}. Everything else needs the player upgrade (an upgrade with the hook {@code cc_polyglot:player}) in the
 * pocket computer's upgrade slots, and changing anything the switch at {@code full}. The upgrade only switches this on: building player access
 * into the pocket computer means dropping {@link #checkUpgrade}.
 * <p>
 * Slots are the player's inventory as {@link Inventory} numbers them: 0–8 the hotbar, 9–35 the rest, 36–39 the armour
 * (feet to head) and 40 the offhand.
 */
public final class PlayerAccess {
    /** The error code when the pocket computer has no player upgrade. */
    public static final String NO_UPGRADE = "ERR_NO_PLAYER_UPGRADE";
    /** The error code when the pocket computer has no charger upgrade. */
    public static final String NO_CHARGER = "ERR_NO_CHARGER";
    /** The error code when the pocket computer carries no battery to charge from. */
    public static final String NO_ENERGY = "ERR_NO_ENERGY";
    /** The error code when an item cannot go into or leave a slot (armour, Curse of Binding). */
    public static final String SLOT = "ERR_PLAYER_SLOT";
    /** The error code when an item cannot be used (it is used over time, or holds no items for a container call). */
    public static final String CANNOT_USE = "ERR_PLAYER_CANNOT_USE";

    /** The number of slots of a player's inventory. */
    public static final int SIZE = Inventory.SLOT_OFFHAND + 1;
    /** The last slot, the offhand. */
    public static final int LAST_SLOT = Inventory.SLOT_OFFHAND;
    /** The first armour slot (the feet). */
    private static final int FIRST_ARMOUR = Inventory.INVENTORY_SIZE;
    /** The armour slots in the inventory's order. */
    private static final EquipmentSlot[] ARMOUR = { EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD };

    private static final String BLOCK = "block";
    private static final String ENTITY = "entity";

    private final IPocketAccess pocket;

    public PlayerAccess(IPocketAccess pocket) {
        this.pocket = pocket;
    }

    // --- Reading: always, unless the switch is off ---------------------------------------------------------------

    public Map<Integer, Detail<ItemBasicDetail>> list() throws ScriptException {
        var inventory = reader().getInventory();
        Map<Integer, Detail<ItemBasicDetail>> result = new LinkedHashMap<>();
        for (var slot = 0; slot < SIZE; slot++) {
            var stack = inventory.getItem(slot);
            if (!stack.isEmpty()) result.put(slot, ItemDetails.basicDetails(stack));
        }
        return result;
    }

    public @Nullable Detail<ItemDetail> getItemDetail(int slot) throws ScriptException {
        var stack = reader().getInventory().getItem(slot);
        return stack.isEmpty() ? null : ItemDetails.details(stack);
    }

    public PlayerAPI.PlayerHands getHands() throws ScriptException {
        var holder = holder();
        return new PlayerAPI.PlayerHands(holder.entity().getInventory().selected, Inventory.SLOT_OFFHAND, holder.slot());
    }

    public PlayerAPI.@Nullable PlayerTarget inspect() throws ScriptException {
        var player = reader();
        return target(player, PocketTarget.crosshair(player));
    }

    /**
     * The target a hit describes, as the player sees it.
     *
     * @param player The player.
     * @param hit    What they hit or look at.
     * @return The target, or {@code null} for a miss.
     */
    public static PlayerAPI.@Nullable PlayerTarget target(ServerPlayer player, HitResult hit) {
        var eye = player.getEyePosition();
        var way = hit.getLocation().subtract(eye);
        var vector = new PlayerAPI.LookVector(way.x, way.y, way.z);
        return switch (hit) {
            case BlockHitResult block when block.getType() == HitResult.Type.BLOCK -> new PlayerAPI.PlayerTarget(
                BLOCK, way.length(), vector, block.getDirection().getSerializedName(),
                BlockDetails.details(new BlockReference(player.level(), block.getBlockPos())), null
            );
            case EntityHitResult entity -> new PlayerAPI.PlayerTarget(
                ENTITY, way.length(), vector, null, null, EntityDetails.details(entity.getEntity())
            );
            default -> null;
        };
    }

    // --- Reading with the upgrade ---------------------------------------------------------------------------------

    public PlayerAPI.PlayerState getState() throws ScriptException {
        var player = upgraded();
        var food = player.getFoodData();
        var effects = player.getActiveEffects().stream()
            .map(effect -> new PlayerAPI.PlayerEffect(
                effect.getEffect().getRegisteredName(), effect.getAmplifier(), effect.getDuration(), effect.isAmbient()
            ))
            .toList();
        return new PlayerAPI.PlayerState(
            player.getHealth(), player.getMaxHealth(), player.getAbsorptionAmount(), player.getArmorValue(),
            food.getFoodLevel(), food.getSaturationLevel(), player.getAirSupply(), player.getMaxAirSupply(),
            player.isOnFire(), Math.max(0, player.getRemainingFireTicks()), player.isFullyFrozen(), effects,
            player.experienceLevel
        );
    }

    public @Nullable Map<Integer, Detail<ItemBasicDetail>> listContainer(int slot) throws ScriptException {
        var player = upgraded();
        var container = itemContainer(player, slot);
        if (container == null) return null;

        Map<Integer, Detail<ItemBasicDetail>> result = new LinkedHashMap<>();
        var i = 0;
        for (var items = container.contents(); items.hasNext(); i++) {
            var stack = items.next();
            if (!stack.isEmpty()) result.put(i, ItemDetails.basicDetails(stack));
        }
        return result;
    }

    public @Nullable Detail<ItemDetail> getContainerItemDetail(int slot, int inner) throws ScriptException {
        var container = requireContainer(upgraded(), slot);
        checkInner(container, inner, "inner");
        var stack = container.getItem(inner);
        return stack.isEmpty() ? null : ItemDetails.details(stack);
    }

    // --- Changing things: the upgrade and full access -------------------------------------------------------------

    public Outcome<Integer> moveItem(int from, int to, Optional<Integer> limit) throws ScriptException {
        var player = writer();
        var inventory = player.getInventory();
        var max = limit.orElse(Integer.MAX_VALUE);
        if (max <= 0 || from == to) return Outcome.nothing(0, "Nothing to move");

        var stack = inventory.getItem(from);
        if (stack.isEmpty()) return Outcome.nothing(0, "No items to move");
        checkMovable(player, from);
        // One of a stack may go into an armour slot (a carved pumpkin): the slot's limit takes care of the count.
        checkFits(player, to, stack.copyWithCount(1));

        var target = inventory.getItem(to);
        if (!target.isEmpty() && !ItemStack.isSameItemSameComponents(stack, target)) {
            return Outcome.nothing(0, "The slot holds another item");
        }

        var room = slotLimit(inventory, to, stack) - target.getCount();
        var count = Math.min(Math.min(room, stack.getCount()), max);
        if (count <= 0) return Outcome.nothing(0, "No space for items");

        if (target.isEmpty()) {
            inventory.setItem(to, stack.split(count));
        } else {
            target.grow(count);
            stack.shrink(count);
        }
        if (stack.isEmpty()) inventory.setItem(from, ItemStack.EMPTY);
        inventory.setChanged();
        return Outcome.done(count);
    }

    public Outcome<Boolean> swapItems(int first, int second) throws ScriptException {
        var player = writer();
        var inventory = player.getInventory();
        var a = inventory.getItem(first);
        var b = inventory.getItem(second);
        if (first == second || (a.isEmpty() && b.isEmpty())) return Outcome.nothing(false, "Nothing to swap");

        checkMovable(player, first);
        checkMovable(player, second);
        if (!b.isEmpty()) checkFits(player, first, b);
        if (!a.isEmpty()) checkFits(player, second, a);

        inventory.setItem(first, b);
        inventory.setItem(second, a);
        inventory.setChanged();
        return Outcome.done(true);
    }

    public Outcome<Integer> dropItem(int slot, Optional<Integer> count) throws ScriptException {
        var player = writer();
        var inventory = player.getInventory();
        var max = count.orElse(Integer.MAX_VALUE);
        if (max <= 0 || inventory.getItem(slot).isEmpty()) return Outcome.nothing(0, "No items to drop");
        checkMovable(player, slot);

        var dropped = inventory.removeItem(slot, max);
        var amount = dropped.getCount();
        player.drop(dropped, false, true);
        inventory.setChanged();
        return Outcome.done(amount);
    }

    public Outcome<Integer> pushToContainer(int slot, int from, Optional<Integer> limit, Optional<Integer> inner) throws ScriptException {
        var player = writer();
        if (from == slot) throw error(SLOT, "Cannot move the container into itself");
        var container = requireContainer(player, slot);
        if (inner.isPresent()) checkInner(container, inner.get(), "inner");
        if (player.getInventory().getItem(from).isEmpty()) return Outcome.nothing(0, "No items to move");
        checkMovable(player, from);

        var source = PlatformHelper.get().wrapContainer(new PlayerSlots(player, new int[]{ from }));
        var target = inner.isPresent() ? container.singleSlot(inner.get()) : container;
        if (target == null) throw new ScriptException("Cannot specify the container's slot for this item");
        return moved(source.moveTo(0, target, limit.orElse(Integer.MAX_VALUE)));
    }

    public Outcome<Integer> pullFromContainer(int slot, int inner, Optional<Integer> limit, Optional<Integer> to) throws ScriptException {
        var player = writer();
        var container = requireContainer(player, slot);
        checkInner(container, inner, "inner");
        if (to.isPresent() && to.get() == slot) throw error(SLOT, "Cannot move items into the container's own slot");

        var slots = to.isPresent()
            ? new int[]{ to.get() }
            : IntStream.range(0, Inventory.INVENTORY_SIZE).filter(i -> i != slot).toArray();
        var target = PlatformHelper.get().wrapContainer(new PlayerSlots(player, slots));
        return moved(container.moveTo(inner, target, limit.orElse(Integer.MAX_VALUE)));
    }

    // --- The crafting grid (#97 P3): the crafting upgrade, the player upgrade, and full access to change it ---------

    public @Nullable Map<Integer, Detail<ItemBasicDetail>> getGrid() throws ScriptException {
        upgraded();
        var crafting = PocketTarget.brain(pocket).crafting();
        if (!crafting.present()) return null;

        Map<Integer, Detail<ItemBasicDetail>> result = new LinkedHashMap<>();
        var grid = crafting.grid();
        for (var slot = 0; slot < grid.getContainerSize(); slot++) {
            var stack = grid.getItem(slot);
            if (!stack.isEmpty()) result.put(slot, ItemDetails.basicDetails(stack));
        }
        return result;
    }

    public Outcome<Integer> toGrid(int slot, int gridSlot, Optional<Integer> count) throws ScriptException {
        var player = writer();
        var grid = grid();
        var inventory = player.getInventory();
        var max = count.orElse(Integer.MAX_VALUE);
        if (max <= 0 || inventory.getItem(slot).isEmpty()) return Outcome.nothing(0, "No items to move");
        checkMovable(player, slot);

        var stack = inventory.removeItem(slot, max);
        var taken = stack.getCount();
        var remainder = InventoryUtil.storeItemsIntoSlot(grid, stack, gridSlot);
        if (!remainder.isEmpty()) {
            var left = inventory.getItem(slot);
            if (left.isEmpty()) {
                inventory.setItem(slot, remainder);
            } else {
                left.grow(remainder.getCount());
            }
        }
        inventory.setChanged();
        return moved(taken - remainder.getCount());
    }

    public Outcome<Integer> fromGrid(int gridSlot, Optional<Integer> count, Optional<Integer> slot) throws ScriptException {
        var player = writer();
        var grid = grid();
        var max = count.orElse(Integer.MAX_VALUE);
        var stack = grid.getItem(gridSlot);
        if (max <= 0 || stack.isEmpty()) return Outcome.nothing(0, "No items to move");

        var taken = grid.removeItem(gridSlot, max);
        var amount = taken.getCount();
        if (slot.isPresent()) {
            storeInto(player, slot.get(), taken);
        } else {
            player.getInventory().add(taken);
        }
        if (!taken.isEmpty()) InventoryUtil.storeItemsIntoSlot(grid, taken, gridSlot);
        player.getInventory().setChanged();
        return moved(amount - taken.getCount());
    }

    public Outcome<Integer> clearGrid() throws ScriptException {
        var player = writer();
        var grid = grid();
        var inventory = player.getInventory();
        var moved = 0;
        for (var slot = 0; slot < grid.getContainerSize(); slot++) {
            var stack = grid.removeItemNoUpdate(slot);
            if (stack.isEmpty()) continue;
            var amount = stack.getCount();
            inventory.add(stack);
            moved += amount - stack.getCount();
            if (!stack.isEmpty()) grid.setItem(slot, stack);
        }
        grid.setChanged();
        inventory.setChanged();
        if (moved == 0) return Outcome.nothing(0, grid.isEmpty() ? "The crafting grid is empty" : "No space for items");
        return Outcome.done(moved);
    }

    public Outcome<Boolean> craft(int count) throws ScriptException {
        var player = writer();
        var grid = grid();
        var results = grid.craft(player.serverLevel(), count);
        if (results == null) throw error(PocketAPI.NO_RECIPE, "No matching recipes");

        for (var stack : results) {
            stack.onCraftedBy(player.level(), player, stack.getCount());
            player.getInventory().placeItemBackInInventory(stack);
        }
        return Outcome.done(true);
    }

    private CraftingGrid grid() throws ScriptException {
        var crafting = PocketTarget.brain(pocket).crafting();
        if (!crafting.present()) throw error(PocketAPI.NO_CRAFTING, "The pocket computer has no crafting grid");
        return crafting.grid();
    }

    /** Put as much of a stack as fits into one of the player's slots, leaving the rest in the stack. */
    private static void storeInto(Player player, int slot, ItemStack stack) throws ScriptException {
        checkFits(player, slot, stack.copyWithCount(1));
        var inventory = player.getInventory();
        var target = inventory.getItem(slot);
        if (!target.isEmpty() && !ItemStack.isSameItemSameComponents(stack, target)) return;

        var count = Math.min(slotLimit(inventory, slot, stack) - target.getCount(), stack.getCount());
        if (count <= 0) return;
        if (target.isEmpty()) {
            inventory.setItem(slot, stack.split(count));
        } else {
            target.grow(count);
            stack.shrink(count);
        }
    }

    /**
     * Use an item as the player themself, on what they look at (E9): the item in the hand not holding the pocket
     * computer, or the item of {@code slot}, swapped into that hand for the action and back after it.
     * <p>
     * The player acts with their main hand, as a click does first (an empty main hand presses a button, an empty
     * offhand does nothing in vanilla). With the pocket computer in the main hand, it moves to the offhand for the
     * action and the item to the main hand.
     *
     * @param slot  The slot of the item to use, or the free hand's item.
     * @param sneak Whether the player sneaks while using it.
     * @return Whether something happened.
     * @throws ScriptException As {@link PlayerAPI#use}.
     */
    public Outcome<Boolean> use(Optional<Integer> slot, boolean sneak) throws ScriptException {
        writer();
        var player = PocketTarget.handHolder(pocket);
        var inventory = player.getInventory();
        var mainSlot = inventory.selected;
        var handSlot = holder().slot() == Inventory.SLOT_OFFHAND ? mainSlot : Inventory.SLOT_OFFHAND;

        var swapFrom = slot.orElse(handSlot);
        if (swapFrom != handSlot) {
            checkMovable(player, swapFrom);
            var stack = inventory.getItem(swapFrom);
            if (!stack.isEmpty()) checkFits(player, handSlot, stack);
            var held = inventory.getItem(handSlot);
            if (!held.isEmpty()) checkFits(player, swapFrom, held);
        }

        swap(inventory, swapFrom, handSlot);
        // The hand's own item waits in the slot meanwhile; what the action adds to the inventory may land there too.
        var waiting = inventory.getItem(swapFrom);
        var waitingCount = waiting.getCount();
        var handsSwapped = handSlot != mainSlot;
        if (handsSwapped) swap(inventory, mainSlot, Inventory.SLOT_OFFHAND);
        var wasSneaking = player.isShiftKeyDown();
        try {
            var stack = player.getMainHandItem();
            if (!stack.isEmpty() && stack.getUseDuration(player) > 0) {
                throw error(CANNOT_USE, "Cannot use an item that is used over time");
            }

            player.setShiftKeyDown(sneak);
            // The program knows what it did: the player's hooks report nothing meanwhile.
            var used = PlayerEventHooks.silenced(player, () -> act(player));
            if (used) player.swing(InteractionHand.MAIN_HAND, true);
            return used ? Outcome.done(true) : Outcome.nothing(false, "Nothing to use the item on");
        } finally {
            player.setShiftKeyDown(wasSneaking);
            if (handsSwapped) swap(inventory, mainSlot, Inventory.SLOT_OFFHAND);
            swapBack(inventory, swapFrom, handSlot, waiting, waitingCount);
        }
    }

    /**
     * Put the used item back into its slot and the hand's own item back into the hand. Items the action added to the
     * slot meanwhile (a milk bucket from a stack of buckets) go elsewhere into the inventory.
     */
    private static void swapBack(Inventory inventory, int slot, int handSlot, ItemStack waiting, int waitingCount) {
        if (slot == handSlot) {
            inventory.setChanged();
            return;
        }

        var now = inventory.getItem(slot);
        var extra = ItemStack.EMPTY;
        if (now != waiting) {
            extra = now;
        } else if (waiting.getCount() > waitingCount) {
            extra = waiting.split(waiting.getCount() - waitingCount);
        }

        inventory.setItem(slot, inventory.getItem(handSlot));
        inventory.setItem(handSlot, waiting.isEmpty() ? ItemStack.EMPTY : waiting);
        if (!extra.isEmpty()) inventory.placeItemBackInInventory(extra);
        inventory.setChanged();
    }

    private boolean act(ServerPlayer player) throws ScriptException {
        var level = player.serverLevel();
        var hand = InteractionHand.MAIN_HAND;
        switch (PocketTarget.crosshair(player)) {
            case EntityHitResult hit -> {
                return PlatformHelper.get().interactWithEntity(player, hit.getEntity(), hit.getLocation());
            }
            case BlockHitResult hit when hit.getType() == HitResult.Type.BLOCK -> {
                if (!level.mayInteract(player, hit.getBlockPos())) {
                    throw error(PocketAPI.PROTECTED, "Cannot use the item here");
                }
                // As the client does: the block first, then the item itself if the block did nothing with it.
                if (player.gameMode.useItemOn(player, level, player.getItemInHand(hand), hand, hit).consumesAction()) {
                    return true;
                }
            }
            default -> {
            }
        }
        return player.gameMode.useItem(player, level, player.getItemInHand(hand), hand).consumesAction();
    }

    // --- Charging: the charger upgrade, unless the switch is off ---------------------------------------------------

    public int charge(int slot, Optional<Integer> limit, boolean charge) throws ScriptException {
        int max = limit.orElse(Integer.MAX_VALUE);
        if (max <= 0) throw new ScriptException("Limit must be > 0");
        var player = charger();
        var brain = PocketTarget.brain(pocket);
        if (PocketCharging.energy(brain) == null) throw error(NO_ENERGY, "The pocket computer carries no battery");
        return PocketCharging.move(brain, player, slot, charge, max);
    }

    public void setAutoCharge(boolean enabled) throws ScriptException {
        var brain = PocketTarget.brain(pocket);
        if (enabled) {
            checkReadable();
            checkCharger(brain);
        }
        brain.setAutoCharge(enabled);
    }

    public boolean isAutoCharge() throws ScriptException {
        return PocketTarget.brain(pocket).isAutoCharge();
    }

    private ServerPlayer charger() throws ScriptException {
        var player = reader();
        checkCharger(PocketTarget.brain(pocket));
        return player;
    }

    private static void checkCharger(PocketBrain brain) throws ScriptException {
        if (!PocketCharging.hasCharger(brain)) throw error(NO_CHARGER, "The pocket computer has no charger upgrade");
    }

    // --- Gates ----------------------------------------------------------------------------------------------------

    private PocketHolder.PlayerHolder holder() throws ScriptException {
        checkReadable();
        return PocketTarget.holder(pocket);
    }

    private ServerPlayer reader() throws ScriptException {
        return holder().entity();
    }

    private ServerPlayer upgraded() throws ScriptException {
        var player = reader();
        checkUpgrade();
        return player;
    }

    private ServerPlayer writer() throws ScriptException {
        var player = upgraded();
        if (Config.pocketPlayerAccess != PlayerAccessLevel.FULL) {
            throw permission("the server lets pocket computers only read the player");
        }
        return player;
    }

    private void checkUpgrade() throws ScriptException {
        if (!hasUpgrade(PocketTarget.brain(pocket))) throw error(NO_UPGRADE, "The pocket computer has no player upgrade");
    }

    /**
     * Whether a pocket computer has the player upgrade.
     *
     * @param brain The pocket computer.
     * @return Whether it has the upgrade.
     */
    public static boolean hasUpgrade(PocketBrain brain) {
        return brain.upgrades().hasHook(ModRegistry.UpgradeHooks.PLAYER.get());
    }

    /**
     * Check that the server lets pocket computers read the player carrying them.
     *
     * @throws ScriptException {@code EPERM} if {@code pocket.player_access} is {@code off}.
     */
    public static void checkReadable() throws ScriptException {
        if (Config.pocketPlayerAccess == PlayerAccessLevel.OFF) {
            throw permission("the server does not let pocket computers reach into players");
        }
    }

    // --- Slots ----------------------------------------------------------------------------------------------------

    /** The item may leave the slot: it is not the running pocket computer, nor armour with Curse of Binding. */
    private void checkMovable(Player player, int slot) throws ScriptException {
        var stack = player.getInventory().getItem(slot);
        if (isPocket(stack)) {
            throw error(ScriptError.Kind.STATE, "EBUSY", "resource busy or locked, the pocket computer cannot move itself");
        }
        if (isArmour(slot) && !player.isCreative() && EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) {
            throw error(SLOT, "The item is bound to its slot");
        }
    }

    private static void checkFits(Player player, int slot, ItemStack stack) throws ScriptException {
        if (!fits(player, slot, stack)) throw error(SLOT, "The item does not fit in slot " + slot);
    }

    /** An armour slot takes one item of its kind (a helmet, a pumpkin, an elytra), every other slot anything. */
    private static boolean fits(Player player, int slot, ItemStack stack) {
        if (!isArmour(slot)) return true;
        return player.getEquipmentSlotForItem(stack) == ARMOUR[slot - FIRST_ARMOUR] && stack.getCount() <= 1;
    }

    private static int slotLimit(Inventory inventory, int slot, ItemStack stack) {
        return isArmour(slot) ? 1 : inventory.getMaxStackSize(stack);
    }

    private static boolean isArmour(int slot) {
        return slot >= FIRST_ARMOUR && slot < Inventory.SLOT_OFFHAND;
    }

    private boolean isPocket(ItemStack stack) {
        try {
            return PocketComputerItem.isServerComputer(PocketTarget.brain(pocket).computer(), stack);
        } catch (ScriptException e) {
            return false;
        }
    }

    private static void swap(Inventory inventory, int a, int b) {
        if (a == b) return;
        var first = inventory.getItem(a);
        inventory.setItem(a, inventory.getItem(b));
        inventory.setItem(b, first);
    }

    // --- Item containers in a slot --------------------------------------------------------------------------------

    private @Nullable ItemContainer itemContainer(Player player, int slot) {
        var inventory = player.getInventory();
        var stack = inventory.getItem(slot);
        if (stack.getCount() != 1 || isPocket(stack)) return null;

        return PlatformHelper.get().getContainer(new PlatformHelper.ItemReference() {
            @Override
            public ItemStack get() {
                return inventory.getItem(slot);
            }

            @Override
            public void set(ItemStack stack) {
                inventory.setItem(slot, stack);
                inventory.setChanged();
            }
        });
    }

    private ItemContainer requireContainer(Player player, int slot) throws ScriptException {
        var container = itemContainer(player, slot);
        if (container == null) throw error(CANNOT_USE, "The item in slot " + slot + " holds no items");
        return container;
    }

    private static void checkInner(ItemContainer container, int inner, String name) throws ScriptException {
        if (inner < 0 || inner >= container.size()) {
            throw new ScriptException("Bad argument " + name + " (out of range: the container has " + container.size() + " slots)");
        }
    }

    private static Outcome<Integer> moved(int result) {
        return result > 0 ? Outcome.done(result) : Outcome.nothing(0, result == ItemContainer.NO_SPACE ? "No space for items" : "No items to move");
    }

    private static ScriptException error(String code, String message) {
        return ScriptError.state(code, message).exception();
    }

    private static ScriptException error(ScriptError.Kind kind, String code, String message) {
        return ScriptError.of(kind, code, code + ": " + message).exception();
    }

    private static ScriptException permission(String message) {
        return error(ScriptError.Kind.PERMISSION, "EPERM", "operation not permitted, " + message);
    }

    /**
     * Some slots of a player's inventory as a container, for moving items between them and an item container: each
     * slot takes only what fits there (armour), and the running pocket computer is never handed out.
     */
    private final class PlayerSlots implements Container {
        private final Player player;
        private final Inventory inventory;
        private final int[] slots;

        PlayerSlots(Player player, int[] slots) {
            this.player = player;
            this.inventory = player.getInventory();
            this.slots = slots;
        }

        @Override
        public int getContainerSize() {
            return slots.length;
        }

        @Override
        public boolean isEmpty() {
            for (var slot : slots) {
                if (!inventory.getItem(slot).isEmpty()) return false;
            }
            return true;
        }

        @Override
        public ItemStack getItem(int index) {
            return inventory.getItem(slots[index]);
        }

        @Override
        public ItemStack removeItem(int index, int count) {
            return isPocket(getItem(index)) ? ItemStack.EMPTY : inventory.removeItem(slots[index], count);
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            return isPocket(getItem(index)) ? ItemStack.EMPTY : inventory.removeItemNoUpdate(slots[index]);
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            inventory.setItem(slots[index], stack);
        }

        @Override
        public int getMaxStackSize() {
            return slots.length == 1 && isArmour(slots[0]) ? 1 : inventory.getMaxStackSize();
        }

        @Override
        public boolean canPlaceItem(int index, ItemStack stack) {
            return fits(player, slots[index], stack.copyWithCount(1));
        }

        @Override
        public void setChanged() {
            inventory.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        @Override
        public void clearContent() {
        }
    }
}
