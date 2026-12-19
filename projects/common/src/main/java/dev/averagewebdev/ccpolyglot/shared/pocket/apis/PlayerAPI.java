// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.apis;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.OneOf;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.shared.details.BlockDetails.BlockDetail;
import dev.averagewebdev.ccpolyglot.shared.details.EntityDetails.EntityDetail;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemDetail;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerAccess;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.CraftingGrid;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The player carrying the pocket computer (#104 P5): their items, what they look at, their state, and acting as them.
 * Only on pocket computers, and only ever the player carrying this one: never another player, nothing on a lectern
 * or when dropped ({@code ERR_POCKET_NO_PLAYER}).
 * <p>
 * Slots are the player's inventory: 0–8 the hotbar, 9–35 the rest, 36–39 the armour (feet, legs, chest, head) and 40
 * the offhand (from 1 in Lua).
 * <p>
 * What a program may do depends on the server and on the pocket computer:
 * <ul>
 *   <li>Reading the player's items and what they look at works unless the server's {@code pocket.player_access} is
 *   {@code off} ({@code EPERM}).</li>
 *   <li>The player's state and the contents of item containers they carry need the player upgrade in the pocket
 *   computer's upgrade slots ({@code ERR_NO_PLAYER_UPGRADE}).</li>
 *   <li>Charging the player's items from the pocket computer's batteries needs the charger upgrade
 *   ({@code ERR_NO_CHARGER}).</li>
 *   <li>Moving, dropping and using items also need the server's {@code pocket.player_access} at {@code full}
 *   ({@code EPERM} under {@code read_only}).</li>
 * </ul>
 * The running pocket computer itself is never moved, dropped or used ({@code EBUSY}).
 * <p>
 * With the crafting upgrade the pocket computer has a 3 × 3 crafting grid of its own, as a crafting turtle has: the
 * player fills it on the pocket computer's screen, a program with the player upgrade and full access through
 * {@link #toGrid}, {@link #fromGrid}, {@link #clearGrid} and {@link #craft}.
 *
 * <pre>{@code
 * import player from 'player';
 *
 * for (const [slot, item] of player.list()) {
 *     console.log(`${slot}: ${item.count} x ${item.name}`);
 * }
 * }</pre>
 *
 * @cc.module internal/player
 */
public class PlayerAPI implements IComputerAPI {
    private static final String BLOCK = "block";
    private static final String ENTITY = "entity";

    private final PlayerAccess access;

    public PlayerAPI(IPocketAccess pocket) {
        access = new PlayerAccess(pocket);
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/player" };
    }

    /**
     * The number of slots of the player's inventory: 41 (36 for the hotbar and the rest, 4 for the armour, 1 for the
     * offhand).
     *
     * @return The number of slots.
     */
    @ScriptFunction
    public final int size() {
        return PlayerAccess.SIZE;
    }

    /**
     * List the player's items: a map with an entry for each slot that holds something, with [some basic
     * information][`item_details`] (the item's {@code name}, the {@code count} and the hash of its components). More
     * comes from {@link #getItemDetail}.
     *
     * <pre>{@code
     * for (const [slot, item] of player.list()) console.log(`${item.count} x ${item.name} in slot ${slot}`);
     * }</pre>
     *
     * @return The items by slot.
     * @throws ScriptException {@code EPERM} if the server's {@code pocket.player_access} is {@code off},
     *                         {@code ERR_POCKET_NO_PLAYER} if no player carries the pocket computer.
     * @cc.see item_details
     */
    @ScriptFunction(mainThread = true)
    public final Map<@Index Integer, Detail<ItemBasicDetail>> list() throws ScriptException {
        return access.list();
    }

    /**
     * [Detailed information][`item_details`] about the item in one of the player's slots: durability, energy, what it
     * holds, its components.
     *
     * <pre>{@code
     * const tool = player.getItemDetail(player.getHands().main);
     * if (tool?.durability !== undefined && tool.durability < 0.1) console.log('Your tool is nearly broken');
     * }</pre>
     *
     * @param slot The slot.
     * @return The item, or {@code null} if the slot is empty.
     * @throws ScriptException As {@link #list}.
     * @cc.see item_details
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable Detail<ItemDetail> getItemDetail(@Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot) throws ScriptException {
        return access.getItemDetail(slot);
    }

    /**
     * Which slots the player's hands are, and where the pocket computer is.
     *
     * <pre>{@code
     * const hands = player.getHands();
     * console.log(`Holding ${player.getItemDetail(hands.main)?.name ?? 'nothing'}`);
     * }</pre>
     *
     * @return The hands.
     * @throws ScriptException As {@link #list}.
     */
    @ScriptFunction(mainThread = true)
    public final PlayerHands getHands() throws ScriptException {
        return access.getHands();
    }

    /**
     * The slots of a player's hands.
     *
     * @param main   The main hand: the selected hotbar slot.
     * @param off    The offhand (always 40, 41 in Lua).
     * @param pocket The slot the pocket computer is in.
     * @cc-r.interface
     */
    public record PlayerHands(@Index int main, @Index int off, @Index int pocket) {
    }

    /**
     * What the player looks at: the block or entity under their crosshair, within their reach, as they see it. Other
     * players are looked through. The pocket computer may be anywhere in the player's inventory.
     * <p>
     * The target has no coordinates: {@code face} is the side of the block looked at, {@code distance} how far it is
     * from the player's eyes, in blocks, and {@code vector} the way there (with a GPS position a program can work out
     * where it is). {@link #use} and an equipped tank's {@code pump} / {@code pour} act on the same target.
     *
     * <pre>{@code
     * const target = player.inspect();
     * if (target?.kind === 'block') console.log(`${target.block!.name}, ${target.face} side`);
     * else if (target?.kind === 'entity') console.log(`a ${target.entity!.name}`);
     * else console.log('Nothing in reach');
     * }</pre>
     *
     * @return The target, or {@code null} if nothing is in reach.
     * @throws ScriptException As {@link #list}.
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable PlayerTarget inspect() throws ScriptException {
        return access.inspect();
    }

    /**
     * What the player looks at.
     *
     * @param kind     {@code "block"} or {@code "entity"}.
     * @param distance How far the point looked at is from the player's eyes, in blocks.
     * @param vector   From the player's eyes to the point looked at, in blocks: its length is {@code distance}.
     * @param face     The side of the block looked at ({@code "north"}, {@code "up"}, …); only for a block.
     * @param block    The block's details; only for a block.
     * @param entity   The entity's details; only for an entity.
     * @cc-r.interface
     */
    public record PlayerTarget(
        @OneOf({ BLOCK, ENTITY }) String kind, double distance, LookVector vector, @Nullable String face,
        @Nullable Detail<BlockDetail> block, @Nullable Detail<EntityDetail> entity
    ) {
    }

    /**
     * A way from the player's eyes, in blocks: east is {@code x}, up {@code y}, south {@code z}.
     *
     * @param x The blocks to the east (west when negative).
     * @param y The blocks up (down when negative).
     * @param z The blocks to the south (north when negative).
     * @cc-r.interface
     */
    public record LookVector(double x, double y, double z) {
    }

    /**
     * The player's state: health, hunger, air, fire, effects. Needs the player upgrade.
     *
     * <pre>{@code
     * const state = player.getState();
     * if (state.onFire) console.log('You are burning!');
     * }</pre>
     *
     * @return The state.
     * @throws ScriptException As {@link #list}, {@code ERR_NO_PLAYER_UPGRADE} without the player upgrade.
     */
    @ScriptFunction(mainThread = true)
    public final PlayerState getState() throws ScriptException {
        return access.getState();
    }

    /**
     * A player's state.
     *
     * @param health          The health, in half hearts.
     * @param maxHealth       The most health.
     * @param absorption      The extra health from absorption.
     * @param armor           The armour points.
     * @param food            The food level, 0 to 20.
     * @param saturation      The saturation.
     * @param air             The air left under water, in ticks.
     * @param maxAir          The most air.
     * @param onFire          Whether the player burns.
     * @param fireTicks       How many more ticks they burn, {@code 0} if they do not.
     * @param frozen          Whether they are fully frozen (powder snow).
     * @param effects         The active effects.
     * @param experienceLevel The experience level.
     * @cc-r.interface
     */
    public record PlayerState(
        double health, double maxHealth, double absorption, int armor, int food, double saturation, int air, int maxAir,
        boolean onFire, int fireTicks, boolean frozen, List<PlayerEffect> effects, int experienceLevel
    ) {
    }

    /**
     * An effect on a player.
     *
     * @param name      The effect's id ({@code "minecraft:fire_resistance"}).
     * @param amplifier The amplifier: {@code 0} for level I.
     * @param duration  The ticks left, {@code -1} for an infinite effect.
     * @param ambient   Whether it comes from a beacon or a conduit.
     * @cc-r.interface
     */
    public record PlayerEffect(String name, int amplifier, int duration, boolean ambient) {
    }

    /**
     * Charge an item of the player from the pocket computer's batteries. Needs the charger upgrade.
     *
     * <pre>{@code
     * // Charge the item in the offhand, at most 1000 FE.
     * player.chargeItem(40, 1000);
     * }</pre>
     *
     * @param slot  The player's slot.
     * @param limit The most energy to move. Defaults to as much as both sides allow.
     * @return The energy moved, {@code 0} if nothing moved (an empty slot, an item that holds no energy or is full,
     * empty batteries, the pocket computer itself).
     * @throws ScriptException As {@link #list}, {@code ERR_NO_CHARGER} without the charger upgrade,
     *                         {@code ERR_NO_ENERGY} if the pocket computer carries no battery, or the limit is not
     *                         positive.
     */
    @ScriptFunction(mainThread = true)
    public final int chargeItem(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot, Optional<Integer> limit
    ) throws ScriptException {
        return access.charge(slot, limit, true);
    }

    /**
     * Take energy from an item of the player into the pocket computer's batteries. Needs the charger upgrade.
     *
     * <pre>{@code
     * player.dischargeItem(0);
     * }</pre>
     *
     * @param slot  The player's slot.
     * @param limit The most energy to move. Defaults to as much as both sides allow.
     * @return The energy moved, {@code 0} if nothing moved (an empty slot, an item that holds no energy or is empty,
     * full batteries, the pocket computer itself).
     * @throws ScriptException As {@link #chargeItem}.
     */
    @ScriptFunction(mainThread = true)
    public final int dischargeItem(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot, Optional<Integer> limit
    ) throws ScriptException {
        return access.charge(slot, limit, false);
    }

    /**
     * Charge the items in the player's hands every tick, as much as they and the pocket computer's batteries allow.
     * Needs the charger upgrade to switch on. Off until switched on; off again when the charger is removed or the
     * computer restarts.
     *
     * <pre>{@code
     * player.setAutoCharge(true);
     * }</pre>
     *
     * @param enabled Whether to charge.
     * @throws ScriptException When switching on: {@code EPERM} if the server's {@code pocket.player_access} is
     *                         {@code off}, {@code ERR_NO_CHARGER} without the charger upgrade.
     */
    @ScriptFunction(mainThread = true)
    public final void setAutoCharge(boolean enabled) throws ScriptException {
        access.setAutoCharge(enabled);
    }

    /**
     * Whether the items in the player's hands are charged every tick.
     *
     * <pre>{@code
     * if (!player.isAutoCharge()) player.setAutoCharge(true);
     * }</pre>
     *
     * @return Whether auto charging is on.
     * @throws ScriptException If the pocket computer is not one of CC: Polyglot's.
     */
    @ScriptFunction(mainThread = true)
    public final boolean isAutoCharge() throws ScriptException {
        return access.isAutoCharge();
    }

    /**
     * List the items inside an item that holds items in one of the player's slots (a shulker box, another mod's
     * backpack), as {@link #list} does for the player. Needs the player upgrade.
     *
     * @param slot The player's slot holding the container.
     * @return The items by the container's slot, or {@code null} if the item there holds no items.
     * @throws ScriptException As {@link #getState}.
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable Map<@Index Integer, Detail<ItemBasicDetail>> listContainer(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot
    ) throws ScriptException {
        return access.listContainer(slot);
    }

    /**
     * [Detailed information][`item_details`] about an item inside an item container in one of the player's slots.
     * Needs the player upgrade.
     *
     * @param slot  The player's slot holding the container.
     * @param inner The container's slot.
     * @return The item, or {@code null} if that slot of the container is empty.
     * @throws ScriptException As {@link #getState}, {@code ERR_PLAYER_CANNOT_USE} if the item holds no items, or the
     *                         container's slot is out of range.
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable Detail<ItemDetail> getContainerItemDetail(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot, @Index @IntegerValued @Range(min = 0) int inner
    ) throws ScriptException {
        return access.getContainerItemDetail(slot, inner);
    }

    /**
     * Move items from one of the player's slots to another: into an empty slot or onto the same item. An armour slot
     * takes one piece of its kind. Needs the player upgrade and full player access.
     *
     * <pre>{@code
     * // Put the item of slot 9 into the hotbar's first slot.
     * player.moveItem(9, 0);
     * }</pre>
     *
     * @param from  The slot to move from.
     * @param to    The slot to move to.
     * @param limit The most items to move. Defaults to as many as fit.
     * @return The number of items moved: {@code 0} if the slot is empty, the other holds another item or is full.
     * @throws ScriptException As {@link #getState}, {@code EPERM} if the server's {@code pocket.player_access} is not
     *                         {@code full}, {@code ERR_PLAYER_SLOT} if the item cannot go into {@code to} or is
     *                         armour with Curse of Binding, {@code EBUSY} for the pocket computer itself.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Integer> moveItem(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int from,
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int to,
        Optional<Integer> limit
    ) throws ScriptException {
        return access.moveItem(from, to, limit);
    }

    /**
     * Swap the items of two of the player's slots, as a player swaps armour or a tool. Needs the player upgrade and
     * full player access.
     *
     * <pre>{@code
     * // Burning: put on the fire protection chestplate from slot 20.
     * if (player.getState().onFire) player.swapItems(20, 38);
     * }</pre>
     *
     * @param first  One slot.
     * @param second The other slot.
     * @return Whether anything was swapped: {@code false} if both slots are empty or the same.
     * @throws ScriptException As {@link #moveItem}.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> swapItems(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int first,
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int second
    ) throws ScriptException {
        return access.swapItems(first, second);
    }

    /**
     * Drop items from one of the player's slots, as the player throws them. Needs the player upgrade and full player
     * access.
     *
     * @param slot  The slot.
     * @param count The most items to drop. Defaults to the whole stack.
     * @return The number of items dropped: {@code 0} if the slot is empty.
     * @throws ScriptException As {@link #moveItem}.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Integer> dropItem(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot, Optional<Integer> count
    ) throws ScriptException {
        return access.dropItem(slot, count);
    }

    /**
     * Move items from one of the player's slots into an item container in another slot (a shulker box, a backpack).
     * Needs the player upgrade and full player access.
     *
     * @param slot  The player's slot holding the container.
     * @param from  The player's slot to move from.
     * @param limit The most items to move. Defaults to the whole stack.
     * @param inner The container's slot to move to. If not given, the items go wherever the container takes them.
     * @return The number of items moved.
     * @throws ScriptException As {@link #moveItem}, {@code ERR_PLAYER_CANNOT_USE} if the item in {@code slot} holds no
     *                         items.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Integer> pushToContainer(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot,
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int from,
        Optional<Integer> limit, @Index @IntegerValued @Range(min = 0) Optional<Integer> inner
    ) throws ScriptException {
        return access.pushToContainer(slot, from, limit, inner);
    }

    /**
     * Move items out of an item container in one of the player's slots into the player's inventory. Needs the player
     * upgrade and full player access.
     *
     * @param slot  The player's slot holding the container.
     * @param inner The container's slot to move from.
     * @param limit The most items to move. Defaults to the whole stack.
     * @param to    The player's slot to move to. If not given, the items go into the hotbar and the rest of the
     *              inventory, as a shift-click puts them.
     * @return The number of items moved.
     * @throws ScriptException As {@link #pushToContainer}.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Integer> pullFromContainer(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot, @Index @IntegerValued @Range(min = 0) int inner,
        Optional<Integer> limit, @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) Optional<Integer> to
    ) throws ScriptException {
        return access.pullFromContainer(slot, inner, limit, to);
    }

    /**
     * What the pocket computer's crafting grid holds. Its nine slots count row by row: 0 to 2 are the top row, 6 to 8
     * the bottom one. Needs the player upgrade.
     *
     * <pre>{@code
     * const grid = player.getGrid();
     * if (grid === null) console.log('No crafting upgrade');
     * }</pre>
     *
     * @return The items by grid slot (empty slots are left out), or {@code null} if the pocket computer has no crafting
     *         grid (the crafting upgrade).
     * @throws ScriptException As {@link #getState}.
     * @see #toGrid
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable Map<@Index Integer, Detail<ItemBasicDetail>> getGrid() throws ScriptException {
        return access.getGrid();
    }

    /**
     * Move items from one of the player's slots into a slot of the crafting grid, where they stack with the same item.
     * Needs the player upgrade and full player access.
     *
     * <pre>{@code
     * // Two planks from slot 9 above each other: sticks.
     * player.toGrid(9, 1, 1);
     * player.toGrid(9, 4, 1);
     * player.craft();
     * }</pre>
     *
     * @param slot     The player's slot to move from.
     * @param gridSlot The grid slot, 0 to 8 (row by row).
     * @param count    The most items to move. Defaults to the whole stack.
     * @return The number of items moved: {@code 0} if the slot is empty, the grid slot holds another item or is full.
     * @throws ScriptException As {@link #moveItem}, {@code ERR_POCKET_NO_CRAFTING} if the pocket computer has no
     *                         crafting grid.
     * @see #fromGrid
     * @see #craft
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Integer> toGrid(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) int slot,
        @Index @IntegerValued @Range(min = 0, max = CraftingGrid.SIZE - 1) int gridSlot,
        @IntegerValued @Range(min = 0, max = 64) Optional<Integer> count
    ) throws ScriptException {
        return access.toGrid(slot, gridSlot, count);
    }

    /**
     * Move items from a slot of the crafting grid into the player's inventory. Needs the player upgrade and full player
     * access.
     *
     * @param gridSlot The grid slot, 0 to 8 (row by row).
     * @param count    The most items to move. Defaults to all of them.
     * @param slot     The player's slot to move to. If not given, the items go where a picked up item goes.
     * @return The number of items moved: {@code 0} if the grid slot is empty or the inventory has no room.
     * @throws ScriptException As {@link #toGrid}, {@code ERR_PLAYER_SLOT} if the item cannot go into {@code slot}.
     * @see #toGrid
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Integer> fromGrid(
        @Index @IntegerValued @Range(min = 0, max = CraftingGrid.SIZE - 1) int gridSlot,
        @IntegerValued @Range(min = 0, max = 64) Optional<Integer> count,
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) Optional<Integer> slot
    ) throws ScriptException {
        return access.fromGrid(gridSlot, count, slot);
    }

    /**
     * Move everything in the crafting grid into the player's inventory; what does not fit stays in the grid. Needs the
     * player upgrade and full player access.
     *
     * @return The number of items moved: {@code 0} if the grid is empty or the inventory full.
     * @throws ScriptException As {@link #toGrid}.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Integer> clearGrid() throws ScriptException {
        return access.clearGrid();
    }

    /**
     * Craft with the items in the crafting grid, as a crafting table does with the same pattern. Each craft uses one
     * item of every filled grid slot; what a recipe leaves (an empty bucket) stays in the grid. The results go into the
     * player's inventory, and are dropped at their feet if it is full. Needs the player upgrade and full player access.
     *
     * @param count The most crafts, else 64; {@code 0} only checks that a recipe matches.
     * @return {@code true} once crafted.
     * @throws ScriptException As {@link #toGrid}, {@code ERR_POCKET_NO_RECIPE} if no recipe matches the grid.
     * @see #toGrid
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> craft(@IntegerValued @Range(min = 0, max = 64) Optional<Integer> count) throws ScriptException {
        return access.craft(count.orElse(64));
    }

    /**
     * Use an item as the player themself on what they look at ({@link #inspect}): shear a sheep, milk a cow, place a
     * block, press a button. The pocket computer must be in one of the player's hands; the item is the one in their
     * other hand, or the item of {@code slot}, which goes into that hand for the use and comes back after it (with
     * what became of it: a bucket of milk). Nothing in reach: the item is used on its own (an ender pearl, a bucket on
     * its own ray). Needs the player upgrade and full player access.
     * <p>
     * Items that are used over time (food, potions, a bow, a shield, a spyglass) cannot be used this way.
     *
     * <pre>{@code
     * // Shear the sheep the player looks at with the shears in slot 5.
     * if (player.inspect()?.entity?.name === 'minecraft:sheep') player.use(5);
     * }</pre>
     *
     * @param slot    The slot of the item to use. Defaults to the item in the hand not holding the pocket computer.
     * @param options Whether to sneak (see {@link PlayerUseOptions}).
     * @return Whether anything happened: {@code false} if the item did nothing there.
     * @throws ScriptException As {@link #moveItem}, {@code ERR_POCKET_NOT_HELD} if the pocket computer is not in a
     *                         hand, {@code ERR_PLAYER_CANNOT_USE} for an item used over time,
     *                         {@code ERR_POCKET_PROTECTED} if the player may not change the block looked at.
     */
    @ScriptFunction(mainThread = true)
    public final Outcome<Boolean> use(
        @Index @IntegerValued @Range(min = 0, max = PlayerAccess.LAST_SLOT) Optional<Integer> slot, Optional<PlayerUseOptions> options
    ) throws ScriptException {
        var sneak = options.map(PlayerUseOptions::sneak).orElse(null);
        return access.use(slot, sneak != null && sneak);
    }

    /**
     * Options for {@link #use}.
     *
     * @param sneak Whether the player sneaks while using the item: a block is then not opened, the item used on it.
     *              Defaults to {@code false}.
     * @cc-r.interface
     * @cc-r.options
     */
    public record PlayerUseOptions(@Nullable Boolean sneak) {
    }
}
