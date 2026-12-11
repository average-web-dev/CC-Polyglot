// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Shapes of the item / block / fluid / entity "detail" tables returned by inventory, turtle, command and fluid
// methods. They are built by detail providers (common/.../shared/details) rather than records, because other mods
// may register providers that add their own fields — hence the index signature on the detailed forms.
// The generated API declarations (common/build/types/js) refer to these by name.

/** A tag set: every tag id the object has, mapped to `true`. */
type TagSet = Record<string, boolean>;

/** Basic item information, as returned by inventory `list()`. */
interface ItemBasicDetail {
    /** The item id, e.g. `"minecraft:dirt"`. */
    name: string;
    count: number;
    /** A hash of the item's non-default components, so otherwise-identical stacks can be told apart. */
    nbt?: string;
}

/**
 * Item information (`getItemDetail`, `turtle.getItemDetail()`, `turtle.getEquippedLeft()`, …). `components`, `tooltip`
 * and other mods' fields only come with the detailed form (`turtle.getItemDetail(slot, true)`, an inventory's
 * `getItemDetail`, the equipped items).
 */
interface ItemDetail extends ItemBasicDetail {
    displayName: string;
    maxCount: number;
    damage?: number;
    maxDamage?: number;
    /** Remaining durability between 0 and 1, when the item shows a durability bar. */
    durability?: number;
    /** The energy (FE) an item that holds energy (a battery) stores, and how much it holds at most. */
    energy?: { stored: number; capacity: number };
    tags: TagSet;
    itemGroups: { id?: string; displayName: string }[];
    lore?: string[];
    enchantments?: { name: string; level: number; displayName: string }[];
    /** `duration` is in seconds (`Infinity` for an endless effect) and missing for an instant one. */
    potionEffects?: { name: string; displayName: string; potency?: number; duration?: number }[];
    unbreakable?: boolean;
    /** The attribute modifiers (`+7 Attack Damage`), hidden ones too. */
    attributes?: {
        /** The attribute id, e.g. `"minecraft:generic.attack_damage"`. */
        attribute: string;
        displayName: string;
        /** The modifier's id. */
        id: string;
        amount: number;
        operation: 'add_value' | 'add_multiplied_base' | 'add_multiplied_total';
        /** Where the item must be, e.g. `"mainhand"`, `"armor"`, `"any"`. */
        slot: string;
    }[];
    /** How many components the item has, its kind's defaults included. */
    componentCount: number;
    /**
     * The tooltip as with advanced tooltips (F3 + H), one line per string, without colours; in the server's language.
     * Missing when it cannot be built on the server.
     */
    tooltip?: string[];
    /**
     * The components that make the item differ from a plain one of its kind, by id, as they are saved (e.g.
     * `{ "minecraft:damage": 5, "mekanism:disassembler_mode": "VEIN" }`). Missing when the server turned them off
     * (`item_components`); some components are never shown (item component tag `cc_polyglot:hidden_item_components`).
     */
    components?: Record<string, unknown>;
    /** Components that could not be shown: too large, or no plain value. */
    componentsOmitted?: string[];
    /** Default components of the item that this stack removed (e.g. `minecraft:food`). */
    componentsRemoved?: string[];
    mapColor?: number;
    mapColour?: number;
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}

/** Information about a block in the world (`turtle.inspect()`, `commands.getBlockInfo()`). */
interface BlockDetail {
    /** The block id, e.g. `"minecraft:oak_log"`. */
    name: string;
    /** The block state's properties, e.g. `{ axis: "x" }`. */
    state: Record<string, string | number | boolean>;
    tags: TagSet;
    mapColor?: number;
    mapColour?: number;
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}

/** {@link BlockDetail} plus the block entity's data, as returned by `commands.getBlockInfo()`. */
interface BlockInfo extends BlockDetail {
    /** The block entity's NBT, if the block has one. */
    nbt?: Record<string, unknown>;
}

/** Basic fluid information, as returned by fluid storage `tanks()`. */
interface FluidBasicDetail {
    /** The fluid id, e.g. `"minecraft:water"`. */
    name: string;
    /** The amount of fluid, in millibuckets. */
    amount: number;
}

/** Information about an entity (`commands.getEntities()`). */
interface EntityDetail {
    /** The entity type id, e.g. `"minecraft:pig"`. */
    name: string;
    displayName: string;
    tags: TagSet;
    health?: number;
    maxHealth?: number;
    /** Fields added by other mods' detail providers. */
    [field: string]: unknown;
}
