// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.scripting.OpenFields;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import dev.averagewebdev.ccpolyglot.shared.CommonHooks;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.util.NBTUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Fallable;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.StreamSupport;

/**
 * Data providers for items. {@link #fill} reads only the stack and fixed game data, so a turtle's basic
 * {@code getItemDetail} runs it on the computer thread, on a copy of the slot.
 */
public class ItemDetails {
    /**
     * The basic information about an item, as inventory {@code list()} returns it.
     *
     * @param name  The item id, e.g. {@code "minecraft:dirt"}.
     * @param count The number of items.
     * @param nbt   A hash of the item's non-default components, so otherwise identical stacks can be told apart.
     * @cc.open Other mods' detail providers may add fields (here only through the full details).
     * @cc-r.interface
     */
    @OpenFields
    public record ItemBasicDetail(String name, int count, @Nullable String nbt) {
    }

    /**
     * Full information about an item ({@code getItemDetail}, {@code turtle.getItemDetail(slot, true)},
     * {@code turtle.getEquippedLeft()}, …).
     *
     * @param name              The item id, e.g. {@code "minecraft:dirt"}.
     * @param count             The number of items.
     * @param nbt               A hash of the item's non-default components.
     * @param displayName       The item's name as a player sees it.
     * @param maxCount          How many of the item fit in one stack.
     * @param damage            The damage taken, if the item can be damaged.
     * @param maxDamage         The damage the item takes before it breaks, if it can be damaged.
     * @param durability        The remaining durability between 0 and 1, when the item shows a durability bar.
     * @param energy            The energy the item holds, if it holds energy (FE).
     * @param holds             What the item holds (items, fluids, energy), if anything: equipped, it is the
     *                          {@code inventory}, {@code fluid_storage} or {@code energy_storage} device.
     * @param block             The block the item places, if it places one.
     * @param tags              Every tag id the item has.
     * @param itemGroups        The creative tabs the item appears on.
     * @param lore              The lines of the item's lore.
     * @param enchantments      The item's enchantments (stored ones of a book too), as its tooltip shows them.
     * @param potionEffects     The effects of a potion, tipped arrow and similar.
     * @param unbreakable       Whether the item is unbreakable (when its tooltip shows it).
     * @param attributes        The item's attribute modifiers, hidden ones too.
     * @param componentCount    How many components the item has, its defaults included.
     * @param mapColor          The map colour of the item's block, if it places one.
     * @param mapColour         The same as {@code mapColor}.
     * @param components        The components that make the item differ from a plain one of its kind, by id, as they
     *                          are saved; only in the detailed form and while the server shows them
     *                          ({@code item_components}).
     * @param componentsOmitted Components that could not be shown: too large, or no plain value.
     * @param componentsRemoved Default components of the item that this stack removed.
     * @param tooltip           The item's tooltip as with advanced tooltips (F3 + H), one string per line; only in
     *                          the detailed form.
     * @cc.open Other mods' detail providers add their own fields.
     * @cc-r.interface
     */
    @OpenFields
    public record ItemDetail(
        String name, int count, @Nullable String nbt, String displayName, int maxCount, @Nullable Integer damage,
        @Nullable Integer maxDamage, @Nullable Double durability, @Nullable ItemEnergy energy, @Nullable ItemHolds holds,
        @Nullable ItemBlock block, Set<String> tags,
        List<ItemGroup> itemGroups, @Nullable List<String> lore, @Nullable List<ItemEnchantment> enchantments,
        @Nullable List<ItemPotionEffect> potionEffects, @Nullable Boolean unbreakable, @Nullable List<ItemAttribute> attributes,
        int componentCount, @Nullable Integer mapColor, @Nullable Integer mapColour,
        @Nullable ScriptObject<String, Object> components, @Nullable List<String> componentsOmitted,
        @Nullable List<String> componentsRemoved, @Nullable List<String> tooltip
    ) {
    }

    /**
     * The energy an item holds.
     *
     * @param stored   The energy stored, in FE.
     * @param capacity The most energy it can hold, in FE.
     */
    public record ItemEnergy(long stored, long capacity) {
    }

    /**
     * What an item holds: a shulker box or another mod's backpack items, a bucket or a tank fluids, a battery energy.
     *
     * @param items  Whether it holds items.
     * @param fluids Whether it holds fluids.
     * @param energy Whether it holds energy.
     */
    public record ItemHolds(boolean items, boolean fluids, boolean energy) {
    }

    /**
     * The block an item places: {@code minecraft:redstone_wire} for redstone dust.
     *
     * @param name  The block's id.
     * @param falls Whether the block falls when nothing holds it up (sand, gravel, concrete powder, anvils).
     */
    public record ItemBlock(String name, boolean falls) {
    }

    /**
     * A creative tab an item appears on.
     *
     * @param id          The tab's id, if it has one.
     * @param displayName The tab's name.
     */
    public record ItemGroup(@Nullable String id, String displayName) {
    }

    /**
     * An enchantment of an item.
     *
     * @param name        The enchantment's id.
     * @param level       Its level.
     * @param displayName Its name and level as the tooltip shows them.
     */
    public record ItemEnchantment(String name, int level, String displayName) {
    }

    /**
     * An effect of a potion.
     *
     * @param name        The effect's id.
     * @param displayName Its name as the tooltip shows it.
     * @param potency     Its potency (II, III, …) if above I.
     * @param duration    Its duration in seconds ({@code Infinity} for an endless effect), missing for an instant one.
     */
    public record ItemPotionEffect(String name, String displayName, @Nullable Integer potency, @Nullable Double duration) {
    }

    /**
     * An attribute modifier of an item ({@code +7 Attack Damage} in its tooltip).
     *
     * @param attribute   The attribute's id.
     * @param displayName The attribute's name.
     * @param id          The modifier's id.
     * @param amount      The amount the modifier adds or multiplies.
     * @param operation   How the amount applies ({@code add_value}, {@code add_multiplied_base}, …).
     * @param slot        Where the item must be for the modifier to apply ({@code mainhand}, {@code any}, …).
     */
    public record ItemAttribute(String attribute, String displayName, String id, double amount, String operation, String slot) {
    }

    /** The basic details of an item, through the registry. */
    @SuppressWarnings("unchecked")
    public static Detail<ItemBasicDetail> basicDetails(ItemStack stack) {
        return (Detail<ItemBasicDetail>) VanillaDetailRegistries.ITEM_STACK.getBasicDetails(stack);
    }

    /** The full details of an item, through the registry (other mods' fields included): on the server thread. */
    @SuppressWarnings("unchecked")
    public static Detail<ItemDetail> details(ItemStack stack) {
        return (Detail<ItemDetail>) VanillaDetailRegistries.ITEM_STACK.getDetails(stack);
    }

    public static ItemBasicDetail basic(ItemStack stack) {
        return new ItemBasicDetail(
            DetailHelpers.getId(BuiltInRegistries.ITEM, stack.getItem()), stack.getCount(),
            getComponentHash(stack.getComponentsPatch())
        );
    }

    private static @Nullable String getComponentHash(DataComponentPatch components) {
        if (components.isEmpty()) return null;

        @SuppressWarnings("deprecation")
        var server = CommonHooks.getServer();
        var registries = server == null ? RegistryAccess.EMPTY : server.registryAccess();
        var nbt = DataComponentPatch.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), components)
            .result().orElse(null);
        return NBTUtil.getNBTHash(nbt);
    }

    /**
     * The full details of an item.
     *
     * @param stack    The item.
     * @param detailed Whether to add the components and the tooltip. Without them this reads only the stack and fixed
     *                 game data, so it may run on the computer thread, on a copy of a slot.
     * @return The details.
     */
    public static ItemDetail of(ItemStack stack, boolean detailed) {
        var damageable = stack.isDamageableItem();
        var platform = PlatformHelper.get();
        var energy = platform.getEnergyStorage(PlatformHelper.ItemReference.readOnly(stack.copyWithCount(1)));
        var holdsItems = platform.getContainer(PlatformHelper.ItemReference.readOnly(stack.copyWithCount(1))) != null;
        var holdsFluids = platform.getFluidContainer(PlatformHelper.ItemReference.readOnly(stack.copyWithCount(1))) != null;
        var lore = stack.get(DataComponents.LORE);
        var enchants = getAllEnchants(stack);
        var effects = getAllEffects(stack);
        var unbreakable = stack.get(DataComponents.UNBREAKABLE);
        var attributes = getAttributes(stack);
        var block = Block.byItem(stack.getItem());
        var mapColour = DetailHelpers.getMapColour(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, block.defaultBlockState());
        var components = detailed ? ItemComponentDetails.read(stack) : ItemComponentDetails.Components.NONE;

        return new ItemDetail(
            DetailHelpers.getId(BuiltInRegistries.ITEM, stack.getItem()), stack.getCount(),
            getComponentHash(stack.getComponentsPatch()),
            stack.getHoverName().getString(), stack.getMaxStackSize(),
            damageable ? stack.getDamageValue() : null, damageable ? stack.getMaxDamage() : null,
            stack.getItem().isBarVisible(stack) ? stack.getItem().getBarWidth(stack) / 13.0 : null,
            energy == null ? null : new ItemEnergy(energy.getEnergyStored(), energy.getMaxEnergyStored()),
            holdsItems || holdsFluids || energy != null ? new ItemHolds(holdsItems, holdsFluids, energy != null) : null,
            block == Blocks.AIR ? null : new ItemBlock(DetailHelpers.getId(BuiltInRegistries.BLOCK, block), block instanceof Fallable),
            DetailHelpers.getTags(stack.getTags()), getItemGroups(stack),
            lore == null || lore.lines().isEmpty() ? null : lore.lines().stream().map(Component::getString).toList(),
            enchants.isEmpty() ? null : enchants, effects.isEmpty() ? null : effects,
            unbreakable != null && unbreakable.showInTooltip() ? Boolean.TRUE : null,
            attributes.isEmpty() ? null : attributes,
            stack.getComponents().size(), mapColour, mapColour,
            components.components(), components.omitted(), components.removed(),
            detailed ? ItemTooltipDetails.read(stack) : null
        );
    }

    /**
     * Retrieve all item groups an item stack pertains to.
     *
     * @param stack Stack to analyse
     * @return A filled list that contains pairs of item group IDs and their display names.
     */
    private static List<ItemGroup> getItemGroups(ItemStack stack) {
        return CreativeModeTabs.allTabs().stream()
            .filter(x -> x.shouldDisplay() && x.getType() == CreativeModeTab.Type.CATEGORY && x.contains(stack))
            .map(group -> {
                var id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(group);
                return new ItemGroup(id == null ? null : id.toString(), group.getDisplayName().getString());
            })
            .toList();
    }

    /**
     * Retrieve all visible enchantments from given stack. Try to follow all tooltip rules : order and visibility.
     *
     * @param stack Stack to analyse
     * @return A filled list that contain all visible enchantments.
     */
    private static List<ItemEnchantment> getAllEnchants(ItemStack stack) {
        var enchants = new ArrayList<ItemEnchantment>(0);
        addEnchantments(stack.get(DataComponents.STORED_ENCHANTMENTS), enchants);
        addEnchantments(stack.get(DataComponents.ENCHANTMENTS), enchants);
        return enchants;
    }

    /**
     * Converts a Mojang enchant map to a script list.
     *
     * @param rawEnchants The raw NBT list of enchantments
     * @param enchants    The enchantment map to add it to.
     * @see EnchantmentHelper
     */
    @SuppressWarnings("NonApiType")
    private static void addEnchantments(@Nullable ItemEnchantments rawEnchants, ArrayList<ItemEnchantment> enchants) {
        if (rawEnchants == null || rawEnchants.isEmpty()) return;

        enchants.ensureCapacity(enchants.size() + rawEnchants.size());

        for (var entry : rawEnchants.entrySet()) {
            var enchantment = entry.getKey();
            var level = entry.getIntValue();
            enchants.add(new ItemEnchantment(
                enchantment.getRegisteredName(), level,
                net.minecraft.world.item.enchantment.Enchantment.getFullname(enchantment, level).getString()
            ));
        }
    }

    /**
     * The attribute modifiers of an item ({@code +7 Attack Damage} in its tooltip), hidden ones too.
     *
     * @param stack Stack to analyse.
     * @return One entry per modifier.
     */
    private static List<ItemAttribute> getAttributes(ItemStack stack) {
        var modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers();
        var attributes = new ArrayList<ItemAttribute>(modifiers.size());
        for (var entry : modifiers) {
            var modifier = entry.modifier();
            attributes.add(new ItemAttribute(
                entry.attribute().getRegisteredName(),
                Component.translatable(entry.attribute().value().getDescriptionId()).getString(),
                modifier.id().toString(), modifier.amount(), modifier.operation().getSerializedName(),
                entry.slot().getSerializedName()
            ));
        }
        return attributes;
    }

    /**
     * Retrieve all potions from given stack.
     *
     * @param stack Stack to analyse.
     * @return A filled list that contain all visible potions.
     */
    private static List<ItemPotionEffect> getAllEffects(ItemStack stack) {
        var effects = stack.get(DataComponents.POTION_CONTENTS);
        if (effects == null) return List.of();

        return StreamSupport.stream(effects.getAllEffects().spliterator(), false).map(p -> {

            var displayName = Component.translatable(p.getDescriptionId());
            if (p.getAmplifier() > 0) {
                displayName = Component.translatable(
                    "potion.withAmplifier", displayName, Component.translatable("potion.potency." + p.getAmplifier())
                );
            }
            // Expose the roman numerals (e.g. Instant Health II), rather than the raw amplifier value.
            Integer potency = p.getAmplifier() > 0 ? p.getAmplifier() + 1 : null;
            Double duration = null;
            if (p.isInfiniteDuration()) {
                duration = Double.POSITIVE_INFINITY;
            } else if (p.getDuration() > 1) {
                duration = p.getDuration() / 20.0 * getPotionDurationMultiplier(stack);
            }
            return new ItemPotionEffect(p.getEffect().getRegisteredName(), displayName.getString(), potency, duration);
        }).toList();
    }

    /**
     * Get the potion duration multiplier for an item, to handle items which have a shorter duration than a normal
     * potion.
     *
     * @param stack The current stack.
     * @return The duration multiplier.
     */
    private static double getPotionDurationMultiplier(ItemStack stack) {
        if (stack.getItem() instanceof LingeringPotionItem) return 0.25;
        if (stack.getItem() instanceof TippedArrowItem) return 0.125;
        return 1.0;
    }
}
