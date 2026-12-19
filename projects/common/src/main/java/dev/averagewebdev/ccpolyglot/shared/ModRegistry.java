// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.component.ComputerComponents;
import dev.averagewebdev.ccpolyglot.api.detail.DetailProvider;
import dev.averagewebdev.ccpolyglot.api.media.IMedia;
import dev.averagewebdev.ccpolyglot.api.network.wired.WiredElement;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.scripting.Events;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.core.util.Colour;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.command.UserLevel;
import dev.averagewebdev.ccpolyglot.shared.command.arguments.ComputerArgumentType;
import dev.averagewebdev.ccpolyglot.shared.command.arguments.RepeatArgumentType;
import dev.averagewebdev.ccpolyglot.shared.command.arguments.TrackingFieldArgumentType;
import dev.averagewebdev.ccpolyglot.shared.common.ClearColourRecipe;
import dev.averagewebdev.ccpolyglot.shared.common.ColourableRecipe;
import dev.averagewebdev.ccpolyglot.shared.common.DefaultBundledRedstoneProvider;
import dev.averagewebdev.ccpolyglot.shared.computer.apis.CommandAPI;
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.CommandComputerBlock;
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.ComputerBlock;
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.ComputerBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.computer.core.TerminalSize;
import dev.averagewebdev.ccpolyglot.shared.computer.inventory.ComputerMenuWithoutInventory;
import dev.averagewebdev.ccpolyglot.shared.computer.items.ServerComputerReference;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.data.BlockNamedEntityLootCondition;
import dev.averagewebdev.ccpolyglot.shared.data.HasComputerIdLootCondition;
import dev.averagewebdev.ccpolyglot.shared.data.PlayerCreativeLootCondition;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentEnergyMethods;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentFluidMethods;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentInventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.integration.PermissionRegistry;
import dev.averagewebdev.ccpolyglot.shared.lectern.CustomLecternBlock;
import dev.averagewebdev.ccpolyglot.shared.lectern.CustomLecternBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.lectern.PocketComputerLecternMenu;
import dev.averagewebdev.ccpolyglot.shared.media.MountMedia;
import dev.averagewebdev.ccpolyglot.shared.media.PrintoutMenu;
import dev.averagewebdev.ccpolyglot.shared.media.items.*;
import dev.averagewebdev.ccpolyglot.shared.media.recipes.DiskRecipe;
import dev.averagewebdev.ccpolyglot.shared.media.recipes.PrintoutRecipe;
import dev.averagewebdev.ccpolyglot.shared.network.container.ComputerContainerData;
import dev.averagewebdev.ccpolyglot.shared.network.container.ContainerData;
import dev.averagewebdev.ccpolyglot.shared.peripheral.PeripheralEvents;
import dev.averagewebdev.ccpolyglot.shared.peripheral.commandblock.CommandBlockPeripheral;
import dev.averagewebdev.ccpolyglot.shared.peripheral.diskdrive.DiskDriveBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.diskdrive.DiskDriveBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.peripheral.diskdrive.DiskDriveMenu;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.*;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wireless.WirelessModemBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wireless.WirelessModemBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.peripheral.printer.PrinterBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.printer.PrinterBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.peripheral.printer.PrinterMenu;
import dev.averagewebdev.ccpolyglot.shared.peripheral.redstone.RedstoneRelayBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.redstone.RedstoneRelayBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.speaker.SpeakerBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.platform.RegistrationHelper;
import dev.averagewebdev.ccpolyglot.shared.platform.RegistryEntry;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PlayerAPI;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketEvents;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketModuleContents;
import dev.averagewebdev.ccpolyglot.shared.pocket.inventory.PocketComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketCompass;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketModem;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketSpeaker;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerEvents;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PocketCharging;
import dev.averagewebdev.ccpolyglot.shared.pocket.recipes.PocketComputerUpgradeRecipe;
import dev.averagewebdev.ccpolyglot.shared.recipe.*;
import dev.averagewebdev.ccpolyglot.shared.recipe.function.CopyComponents;
import dev.averagewebdev.ccpolyglot.shared.recipe.function.RecipeFunction;
import dev.averagewebdev.ccpolyglot.shared.tank.TankBlock;
import dev.averagewebdev.ccpolyglot.shared.tank.TankBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.FurnaceFuelHandler;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.apis.CraftOSTurtleAPI;
import dev.averagewebdev.ccpolyglot.shared.turtle.apis.TurtleAPI;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlock;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.BurnerContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.TurtleMenu;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.MultiTankContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.MultiTankItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.recipes.TurtleUpgradeRecipe;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleCompass;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.TurtleHands;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleModem;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleSpeaker;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttribute;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeHook;
import dev.averagewebdev.ccpolyglot.shared.util.DataComponentUtil;
import dev.averagewebdev.ccpolyglot.shared.util.NonNegativeId;
import dev.averagewebdev.ccpolyglot.shared.util.StorageCapacity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Registers CC: Polyglot's registry entries and additional objects, such as {@link CauldronInteraction}s and
 * {@link DetailProvider}s.
 * <p>
 * The functions in this class should be called from a loader-specific class.
 */
public final class ModRegistry {
    private ModRegistry() {
    }

    public static final class Blocks {
        static final RegistrationHelper<Block> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.BLOCK);

        private static BlockBehaviour.Properties properties() {
            return BlockBehaviour.Properties.of().strength(2);
        }

        private static BlockBehaviour.Properties redstoneConductor() {
            // Computers shouldn't conduct redstone through them, so set isRedstoneConductor to false. This still allows
            // redstone to connect to computers though as it's a signal source.
            return properties().isRedstoneConductor((block, level, blockPos) -> false);
        }

        private static BlockBehaviour.Properties turtleProperties() {
            return BlockBehaviour.Properties.of().strength(2.5f);
        }

        private static BlockBehaviour.Properties modemProperties() {
            return BlockBehaviour.Properties.of().strength(1.5f);
        }

        public static final RegistryEntry<ComputerBlock<ComputerBlockEntity>> COMPUTER_NORMAL = REGISTRY.register("computer_normal",
            () -> new ComputerBlock<>(redstoneConductor().mapColor(MapColor.STONE), BlockEntities.COMPUTER_NORMAL));
        public static final RegistryEntry<ComputerBlock<ComputerBlockEntity>> COMPUTER_ADVANCED = REGISTRY.register("computer_advanced",
            () -> new ComputerBlock<>(redstoneConductor().mapColor(MapColor.GOLD), BlockEntities.COMPUTER_ADVANCED));
        public static final RegistryEntry<ComputerBlock<ComputerBlockEntity>> COMPUTER_COMMAND = REGISTRY.register("computer_command",
            () -> new CommandComputerBlock<>(redstoneConductor().strength(-1, 6000000.0F), BlockEntities.COMPUTER_COMMAND));

        public static final RegistryEntry<TurtleBlock> TURTLE_NORMAL = REGISTRY.register("turtle_normal",
            () -> new TurtleBlock(turtleProperties().mapColor(MapColor.STONE), CarrierTier.BASIC, BlockEntities.TURTLE_NORMAL));
        public static final RegistryEntry<TurtleBlock> TURTLE_ADVANCED = REGISTRY.register("turtle_advanced",
            () -> new TurtleBlock(turtleProperties().mapColor(MapColor.GOLD).explosionResistance(TurtleBlock.IMMUNE_EXPLOSION_RESISTANCE), CarrierTier.ADVANCED, BlockEntities.TURTLE_ADVANCED));
        public static final RegistryEntry<TurtleBlock> TURTLE_NETHERITE = REGISTRY.register("turtle_netherite",
            () -> new TurtleBlock(turtleProperties().mapColor(MapColor.COLOR_BLACK).sound(SoundType.NETHERITE_BLOCK).explosionResistance(TurtleBlock.IMMUNE_EXPLOSION_RESISTANCE), CarrierTier.NETHERITE, BlockEntities.TURTLE_NETHERITE));

        public static final RegistryEntry<SpeakerBlock> SPEAKER = REGISTRY.register("speaker", () -> new SpeakerBlock(properties().mapColor(MapColor.STONE)));

        public static final RegistryEntry<TankBlock> TANK = REGISTRY.register("tank", () -> new TankBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_ORANGE).strength(0.3f).sound(SoundType.GLASS).noOcclusion()
            .isValidSpawn(Blocks::never).isRedstoneConductor(Blocks::never).isSuffocating(Blocks::never).isViewBlocking(Blocks::never)
        ));

        private static boolean never(BlockState state, BlockGetter level, BlockPos pos) {
            return false;
        }

        private static boolean never(BlockState state, BlockGetter level, BlockPos pos, EntityType<?> type) {
            return false;
        }
        public static final RegistryEntry<DiskDriveBlock> DISK_DRIVE = REGISTRY.register("disk_drive", () -> new DiskDriveBlock(properties().mapColor(MapColor.STONE)));
        public static final RegistryEntry<PrinterBlock> PRINTER = REGISTRY.register("printer", () -> new PrinterBlock(properties().mapColor(MapColor.STONE)));

        public static final RegistryEntry<MonitorBlock> MONITOR_NORMAL = REGISTRY.register("monitor_normal",
            () -> new MonitorBlock(properties().mapColor(MapColor.STONE), BlockEntities.MONITOR_NORMAL));
        public static final RegistryEntry<MonitorBlock> MONITOR_ADVANCED = REGISTRY.register("monitor_advanced",
            () -> new MonitorBlock(properties().mapColor(MapColor.GOLD), BlockEntities.MONITOR_ADVANCED));

        public static final RegistryEntry<WirelessModemBlock> WIRELESS_MODEM_NORMAL = REGISTRY.register("wireless_modem_normal",
            () -> new WirelessModemBlock(properties().mapColor(MapColor.STONE), BlockEntities.WIRELESS_MODEM_NORMAL));
        public static final RegistryEntry<WirelessModemBlock> WIRELESS_MODEM_ADVANCED = REGISTRY.register("wireless_modem_advanced",
            () -> new WirelessModemBlock(properties().mapColor(MapColor.GOLD), BlockEntities.WIRELESS_MODEM_ADVANCED));

        public static final RegistryEntry<WiredModemFullBlock> WIRED_MODEM_FULL = REGISTRY.register("wired_modem_full",
            () -> new WiredModemFullBlock(modemProperties().mapColor(MapColor.STONE)));
        public static final RegistryEntry<CableBlock> CABLE = REGISTRY.register("cable", () -> new CableBlock(modemProperties().mapColor(MapColor.STONE)));

        public static final RegistryEntry<CustomLecternBlock> LECTERN = REGISTRY.register("lectern", () -> new CustomLecternBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(2.5F).sound(SoundType.WOOD).ignitedByLava()
        ));

        public static final RegistryEntry<RedstoneRelayBlock> REDSTONE_RELAY = REGISTRY.register("redstone_relay",
            () -> new RedstoneRelayBlock(redstoneConductor().mapColor(MapColor.STONE)));
    }

    public static class BlockEntities {
        static final RegistrationHelper<BlockEntityType<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.BLOCK_ENTITY_TYPE);

        private static <T extends BlockEntity> RegistryEntry<BlockEntityType<T>> ofBlock(RegistryEntry<? extends Block> block, BlockEntityType.BlockEntitySupplier<T> factory) {
            return REGISTRY.register(block.id().getPath(), () -> BlockEntityType.Builder.of(factory, block.get()).build(null));
        }

        public static final RegistryEntry<BlockEntityType<MonitorBlockEntity>> MONITOR_NORMAL =
            ofBlock(Blocks.MONITOR_NORMAL, (p, s) -> new MonitorBlockEntity(BlockEntities.MONITOR_NORMAL.get(), p, s, false));
        public static final RegistryEntry<BlockEntityType<MonitorBlockEntity>> MONITOR_ADVANCED =
            ofBlock(Blocks.MONITOR_ADVANCED, (p, s) -> new MonitorBlockEntity(BlockEntities.MONITOR_ADVANCED.get(), p, s, true));

        public static final RegistryEntry<BlockEntityType<ComputerBlockEntity>> COMPUTER_NORMAL =
            ofBlock(Blocks.COMPUTER_NORMAL, (p, s) -> new ComputerBlockEntity(BlockEntities.COMPUTER_NORMAL.get(), p, s, ComputerFamily.NORMAL));
        public static final RegistryEntry<BlockEntityType<ComputerBlockEntity>> COMPUTER_ADVANCED =
            ofBlock(Blocks.COMPUTER_ADVANCED, (p, s) -> new ComputerBlockEntity(BlockEntities.COMPUTER_ADVANCED.get(), p, s, ComputerFamily.ADVANCED));
        public static final RegistryEntry<BlockEntityType<ComputerBlockEntity>> COMPUTER_COMMAND =
            ofBlock(Blocks.COMPUTER_COMMAND, (p, s) -> new ComputerBlockEntity(BlockEntities.COMPUTER_COMMAND.get(), p, s, ComputerFamily.COMMAND));

        public static final RegistryEntry<BlockEntityType<TurtleBlockEntity>> TURTLE_NORMAL =
            ofBlock(Blocks.TURTLE_NORMAL, (p, s) -> new TurtleBlockEntity(BlockEntities.TURTLE_NORMAL.get(), p, s, ComputerFamily.NORMAL, CarrierTier.BASIC));
        public static final RegistryEntry<BlockEntityType<TurtleBlockEntity>> TURTLE_ADVANCED =
            ofBlock(Blocks.TURTLE_ADVANCED, (p, s) -> new TurtleBlockEntity(BlockEntities.TURTLE_ADVANCED.get(), p, s, ComputerFamily.ADVANCED, CarrierTier.ADVANCED));
        public static final RegistryEntry<BlockEntityType<TurtleBlockEntity>> TURTLE_NETHERITE =
            ofBlock(Blocks.TURTLE_NETHERITE, (p, s) -> new TurtleBlockEntity(BlockEntities.TURTLE_NETHERITE.get(), p, s, ComputerFamily.ADVANCED, CarrierTier.NETHERITE));

        public static final RegistryEntry<BlockEntityType<SpeakerBlockEntity>> SPEAKER =
            ofBlock(Blocks.SPEAKER, (p, s) -> new SpeakerBlockEntity(BlockEntities.SPEAKER.get(), p, s));
        public static final RegistryEntry<BlockEntityType<TankBlockEntity>> TANK =
            ofBlock(Blocks.TANK, (p, s) -> new TankBlockEntity(BlockEntities.TANK.get(), p, s));
        public static final RegistryEntry<BlockEntityType<DiskDriveBlockEntity>> DISK_DRIVE =
            ofBlock(Blocks.DISK_DRIVE, (p, s) -> new DiskDriveBlockEntity(BlockEntities.DISK_DRIVE.get(), p, s));
        public static final RegistryEntry<BlockEntityType<PrinterBlockEntity>> PRINTER =
            ofBlock(Blocks.PRINTER, (p, s) -> new PrinterBlockEntity(BlockEntities.PRINTER.get(), p, s));
        public static final RegistryEntry<BlockEntityType<WiredModemFullBlockEntity>> WIRED_MODEM_FULL =
            ofBlock(Blocks.WIRED_MODEM_FULL, (p, s) -> new WiredModemFullBlockEntity(BlockEntities.WIRED_MODEM_FULL.get(), p, s));
        public static final RegistryEntry<BlockEntityType<CableBlockEntity>> CABLE =
            ofBlock(Blocks.CABLE, (p, s) -> new CableBlockEntity(BlockEntities.CABLE.get(), p, s));

        public static final RegistryEntry<BlockEntityType<WirelessModemBlockEntity>> WIRELESS_MODEM_NORMAL =
            ofBlock(Blocks.WIRELESS_MODEM_NORMAL, (p, s) -> new WirelessModemBlockEntity(BlockEntities.WIRELESS_MODEM_NORMAL.get(), p, s, false));
        public static final RegistryEntry<BlockEntityType<WirelessModemBlockEntity>> WIRELESS_MODEM_ADVANCED =
            ofBlock(Blocks.WIRELESS_MODEM_ADVANCED, (p, s) -> new WirelessModemBlockEntity(BlockEntities.WIRELESS_MODEM_ADVANCED.get(), p, s, true));

        public static final RegistryEntry<BlockEntityType<CustomLecternBlockEntity>> LECTERN = ofBlock(Blocks.LECTERN, CustomLecternBlockEntity::new);

        public static final RegistryEntry<BlockEntityType<RedstoneRelayBlockEntity>> REDSTONE_RELAY = ofBlock(Blocks.REDSTONE_RELAY, RedstoneRelayBlockEntity::new);
    }

    public static final class Items {
        static final RegistrationHelper<Item> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.ITEM);

        private static Item.Properties properties() {
            return new Item.Properties();
        }

        private static <B extends Block, I extends Item> RegistryEntry<I> ofBlock(RegistryEntry<B> parent, BiFunction<B, Item.Properties, I> supplier) {
            return REGISTRY.register(parent.id().getPath(), () -> supplier.apply(parent.get(), properties()));
        }

        public static final RegistryEntry<BlockItem> COMPUTER_NORMAL = ofBlock(Blocks.COMPUTER_NORMAL, BlockItem::new);
        public static final RegistryEntry<BlockItem> COMPUTER_ADVANCED = ofBlock(Blocks.COMPUTER_ADVANCED, BlockItem::new);
        public static final RegistryEntry<GameMasterBlockItem> COMPUTER_COMMAND = ofBlock(Blocks.COMPUTER_COMMAND, GameMasterBlockItem::new);

        public static final RegistryEntry<PocketComputerItem> POCKET_COMPUTER_NORMAL = REGISTRY.register("pocket_computer_normal",
            () -> new PocketComputerItem(properties().stacksTo(1), ComputerFamily.NORMAL, CarrierTier.BASIC));
        public static final RegistryEntry<PocketComputerItem> POCKET_COMPUTER_ADVANCED = REGISTRY.register("pocket_computer_advanced",
            () -> new PocketComputerItem(properties().stacksTo(1), ComputerFamily.ADVANCED, CarrierTier.ADVANCED));
        public static final RegistryEntry<PocketComputerItem> POCKET_COMPUTER_NETHERITE = REGISTRY.register("pocket_computer_netherite",
            () -> new PocketComputerItem(properties().stacksTo(1).fireResistant(), ComputerFamily.ADVANCED, CarrierTier.NETHERITE));

        public static final RegistryEntry<TurtleItem> TURTLE_NORMAL = ofBlock(Blocks.TURTLE_NORMAL, TurtleItem::new);
        public static final RegistryEntry<TurtleItem> TURTLE_ADVANCED = ofBlock(Blocks.TURTLE_ADVANCED, TurtleItem::new);
        public static final RegistryEntry<TurtleItem> TURTLE_NETHERITE = ofBlock(Blocks.TURTLE_NETHERITE, (block, properties) -> new TurtleItem(block, properties.fireResistant()));

        public static final RegistryEntry<DiskItem> DISK =
            REGISTRY.register("disk", () -> new DiskItem(properties().stacksTo(1)));

        private static Item.Properties printoutProperties() {
            return properties().stacksTo(1).component(DataComponents.PRINTOUT.get(), PrintoutData.EMPTY);
        }

        public static final RegistryEntry<PrintoutItem> PRINTED_PAGE = REGISTRY.register("printed_page",
            () -> new PrintoutItem(printoutProperties()));
        public static final RegistryEntry<PrintoutItem> PRINTED_PAGES = REGISTRY.register("printed_pages",
            () -> new PrintoutItem(printoutProperties()));
        public static final RegistryEntry<PrintoutItem> PRINTED_BOOK = REGISTRY.register("printed_book",
            () -> new PrintoutItem(printoutProperties()));

        public static final RegistryEntry<BlockItem> SPEAKER = ofBlock(Blocks.SPEAKER, BlockItem::new);
        public static final RegistryEntry<BlockItem> DISK_DRIVE = ofBlock(Blocks.DISK_DRIVE, BlockItem::new);
        public static final RegistryEntry<BlockItem> PRINTER = ofBlock(Blocks.PRINTER, BlockItem::new);
        public static final RegistryEntry<BlockItem> MONITOR_NORMAL = ofBlock(Blocks.MONITOR_NORMAL, BlockItem::new);
        public static final RegistryEntry<BlockItem> MONITOR_ADVANCED = ofBlock(Blocks.MONITOR_ADVANCED, BlockItem::new);
        public static final RegistryEntry<BlockItem> WIRELESS_MODEM_NORMAL = ofBlock(Blocks.WIRELESS_MODEM_NORMAL, BlockItem::new);
        public static final RegistryEntry<BlockItem> WIRELESS_MODEM_ADVANCED = ofBlock(Blocks.WIRELESS_MODEM_ADVANCED, BlockItem::new);
        public static final RegistryEntry<BlockItem> WIRED_MODEM_FULL = ofBlock(Blocks.WIRED_MODEM_FULL, BlockItem::new);
        public static final RegistryEntry<BlockItem> REDSTONE_RELAY = ofBlock(Blocks.REDSTONE_RELAY, BlockItem::new);

        public static final RegistryEntry<CableBlockItem.Cable> CABLE = REGISTRY.register("cable",
            () -> new CableBlockItem.Cable(Blocks.CABLE.get(), properties()));
        public static final RegistryEntry<CableBlockItem.WiredModem> WIRED_MODEM = REGISTRY.register("wired_modem",
            () -> new CableBlockItem.WiredModem(Blocks.CABLE.get(), properties()));

        public static final RegistryEntry<TankItem> TANK = ofBlock(Blocks.TANK, (block, properties) -> new TankItem(block, properties.stacksTo(1)));
        public static final RegistryEntry<MultiTankItem> MULTI_TANK = REGISTRY.register("multi_tank", () -> new MultiTankItem(properties().stacksTo(1)));
        public static final RegistryEntry<Item> MECHANICAL_HAND = REGISTRY.register("mechanical_hand", () -> new Item(properties()));
        public static final RegistryEntry<Item> POCKET_CHARGER = REGISTRY.register("pocket_charger", () -> new Item(properties()));
    }

    public static final class DataComponents {
        static final RegistrationHelper<DataComponentType<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.DATA_COMPONENT_TYPE);

        private static <T> RegistryEntry<DataComponentType<T>> register(String name, UnaryOperator<DataComponentType.Builder<T>> unaryOperator) {
            return REGISTRY.register(name, () -> unaryOperator.apply(DataComponentType.builder()).build());
        }

        /**
         * The id of a computer.
         */
        public static final RegistryEntry<DataComponentType<NonNegativeId>> COMPUTER_ID = register("computer_id", b -> b
            .persistent(NonNegativeId.CODEC).networkSynchronized(NonNegativeId.STREAM_CODEC)
        );

        /**
         * The storage capacity of a computer or disk.
         */
        public static final RegistryEntry<DataComponentType<StorageCapacity>> STORAGE_CAPACITY = register("storage_capacity", b -> b
            .persistent(StorageCapacity.CODEC).networkSynchronized(StorageCapacity.STREAM_CODEC)
        );

        /**
         * The terminal size of a computer.
         */
        public static final RegistryEntry<DataComponentType<TerminalSize>> TERMINAL_SIZE = register("terminal_size", b -> b
            .persistent(TerminalSize.CODEC).networkSynchronized(TerminalSize.STREAM_CODEC)
        );

        /**
         * The fuel level of a turtle.
         */
        public static final RegistryEntry<DataComponentType<Integer>> FUEL = register("fuel", b -> b
            .persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT)
        );

        /**
         * What a turtle's burner holds: the item in its slot and a burn in progress (#118).
         */
        public static final RegistryEntry<DataComponentType<BurnerContents>> TURTLE_BURNER = register("turtle_burner", b -> b
            .persistent(BurnerContents.CODEC).networkSynchronized(BurnerContents.STREAM_CODEC)
        );

        /**
         * The items in a turtle's upgrade slots (#97).
         */
        public static final RegistryEntry<DataComponentType<ItemContainerContents>> TURTLE_UPGRADES = register("turtle_upgrades", b -> b
            .persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC)
        );

        /**
         * The modules in a turtle's module slots (#97).
         */
        public static final RegistryEntry<DataComponentType<TurtleModuleContents>> TURTLE_MODULES = register("turtle_modules", b -> b
            .persistent(TurtleModuleContents.CODEC).networkSynchronized(TurtleModuleContents.STREAM_CODEC)
        );

        /**
         * The items in a turtle's hands (#97): left, then right.
         */
        public static final RegistryEntry<DataComponentType<ItemContainerContents>> TURTLE_HANDS = register("turtle_hands", b -> b
            .persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC)
        );

        /**
         * The items in a turtle's crafting grid (#97 P3), row by row.
         */
        public static final RegistryEntry<DataComponentType<ItemContainerContents>> TURTLE_CRAFTING = register("turtle_crafting", b -> b
            .persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC)
        );

        /**
         * The items in a pocket computer's crafting grid (#97 P3), row by row.
         */
        public static final RegistryEntry<DataComponentType<ItemContainerContents>> POCKET_CRAFTING = register("pocket_crafting", b -> b
            .persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC)
        );

        /**
         * The overlay on a turtle.
         */
        public static final RegistryEntry<DataComponentType<Holder<TurtleOverlay>>> OVERLAY = register("overlay", b -> b
            .persistent(TurtleOverlay.CODEC).networkSynchronized(TurtleOverlay.STREAM_CODEC)
        );

        /**
         * The modules in a pocket computer's module slots (#97).
         *
         * @see PocketComputerItem
         */
        public static final RegistryEntry<DataComponentType<PocketModuleContents>> POCKET_MODULES = register("pocket_modules", b -> b
            .persistent(PocketModuleContents.CODEC).networkSynchronized(PocketModuleContents.STREAM_CODEC)
        );

        /**
         * The items in a pocket computer's upgrade slots (#97).
         */
        public static final RegistryEntry<DataComponentType<ItemContainerContents>> POCKET_UPGRADES = register("pocket_upgrades", b -> b
            .persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC)
        );

        /**
         * A reference to the currently running {@link dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer}.
         *
         * @see ServerComputerReference
         * @see PocketComputerItem
         */
        public static final RegistryEntry<DataComponentType<ServerComputerReference>> COMPUTER = register("computer", b -> b
            .persistent(ServerComputerReference.CODEC).networkSynchronized(ServerComputerReference.STREAM_CODEC)
        );

        /**
         * Whether this item is currently on.
         *
         * @see PocketComputerItem
         * @see TurtleModem
         */
        public static final RegistryEntry<DataComponentType<Boolean>> ON = register("on", b -> b
            .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL)
        );

        /**
         * The id of a disk.
         */
        public static final RegistryEntry<DataComponentType<NonNegativeId>> DISK_ID = register("disk_id", b -> b
            .persistent(NonNegativeId.CODEC).networkSynchronized(NonNegativeId.STREAM_CODEC)
        );

        /**
         * The id and UUID of the device a turtle or pocket upgrade provides, kept in its upgrade data.
         *
         * @see dev.averagewebdev.ccpolyglot.shared.computer.core.DeviceIds
         */
        public static final RegistryEntry<DataComponentType<DeviceIds.Stored>> DEVICE_ID = register("device_id", b -> b
            .persistent(DeviceIds.Stored.CODEC).networkSynchronized(DeviceIds.Stored.STREAM_CODEC)
        );

        /**
         * The contents of a printed page/printed pages.
         *
         * @see PrintoutItem
         * @see PrintoutData
         */
        public static final RegistryEntry<DataComponentType<PrintoutData>> PRINTOUT = register("printout", b -> b
            .persistent(PrintoutData.CODEC).networkSynchronized(PrintoutData.STREAM_CODEC)
        );

        /**
         * The fluid in a tank.
         *
         * @see TankItem
         * @see TankContents
         */
        public static final RegistryEntry<DataComponentType<TankContents>> TANK_CONTENTS = register("tank_contents", b -> b
            .persistent(TankContents.CODEC).networkSynchronized(TankContents.STREAM_CODEC)
        );

        /**
         * The fluids in a multi-tank.
         *
         * @see MultiTankItem
         * @see MultiTankContents
         */
        public static final RegistryEntry<DataComponentType<MultiTankContents>> MULTI_TANK_CONTENTS = register("multi_tank_contents", b -> b
            .persistent(MultiTankContents.CODEC).networkSynchronized(MultiTankContents.STREAM_CODEC)
        );
    }

    public static class TurtleUpgradeTypes {
        static final RegistrationHelper<UpgradeType<? extends ITurtleUpgrade>> REGISTRY = PlatformHelper.get().createRegistrationHelper(ITurtleUpgrade.typeRegistry());

        public static final RegistryEntry<UpgradeType<TurtleSpeaker>> SPEAKER =
            REGISTRY.register("speaker", () -> UpgradeType.simpleWithCustomItem(TurtleSpeaker::new));
        public static final RegistryEntry<UpgradeType<TurtleModem>> WIRELESS_MODEM =
            REGISTRY.register("wireless_modem", () -> UpgradeType.create(TurtleModem.CODEC));
        public static final RegistryEntry<UpgradeType<TurtleCompass>> COMPASS =
            REGISTRY.register("compass", () -> UpgradeType.simpleWithCustomItem(TurtleCompass::new));

        public static final RegistryEntry<UpgradeType<TurtleEquipment>> EQUIPMENT =
            REGISTRY.register("equipment", () -> UpgradeType.simpleWithCustomIngredient(TurtleEquipment::new));

    }

    public static class PocketUpgradeTypes {
        static final RegistrationHelper<UpgradeType<? extends IPocketUpgrade>> REGISTRY = PlatformHelper.get().createRegistrationHelper(IPocketUpgrade.typeRegistry());

        public static final RegistryEntry<UpgradeType<PocketSpeaker>> SPEAKER =
            REGISTRY.register("speaker", () -> UpgradeType.simpleWithCustomItem(PocketSpeaker::new));
        public static final RegistryEntry<UpgradeType<PocketModem>> WIRELESS_MODEM = REGISTRY.register("wireless_modem", () -> UpgradeType.create(PocketModem.CODEC));
        public static final RegistryEntry<UpgradeType<PocketCompass>> COMPASS =
            REGISTRY.register("compass", () -> UpgradeType.simpleWithCustomItem(PocketCompass::new));
        public static final RegistryEntry<UpgradeType<PocketEquipment>> EQUIPMENT =
            REGISTRY.register("equipment", () -> UpgradeType.simpleWithCustomIngredient(PocketEquipment::new));
    }

    public static class Menus {
        static final RegistrationHelper<MenuType<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.MENU);

        public static final RegistryEntry<MenuType<ComputerMenuWithoutInventory>> COMPUTER = REGISTRY.register("computer",
            () -> ContainerData.toType(ComputerContainerData.STREAM_CODEC, (id, inv, data) -> new ComputerMenuWithoutInventory(Menus.COMPUTER.get(), id, inv, data)));

        public static final RegistryEntry<MenuType<ComputerMenuWithoutInventory>> POCKET_COMPUTER_NO_TERM = REGISTRY.register("pocket_computer_no_term",
            () -> ContainerData.toType(ComputerContainerData.STREAM_CODEC, (id, inv, data) -> new ComputerMenuWithoutInventory(Menus.POCKET_COMPUTER_NO_TERM.get(), id, inv, data)));

        public static final RegistryEntry<MenuType<PocketComputerMenu>> POCKET_COMPUTER = REGISTRY.register("pocket_computer",
            () -> ContainerData.toType(PocketComputerMenu.Data.STREAM_CODEC, PocketComputerMenu::ofMenuData));

        public static final RegistryEntry<MenuType<PocketComputerLecternMenu>> POCKET_COMPUTER_LECTERN = REGISTRY.register("pocket_computer_lectern",
            () -> ContainerData.toType(PocketComputerLecternMenu.Data.STREAM_CODEC, PocketComputerLecternMenu::new));

        public static final RegistryEntry<MenuType<TurtleMenu>> TURTLE = REGISTRY.register("turtle",
            () -> ContainerData.toType(ComputerContainerData.STREAM_CODEC, TurtleMenu::ofMenuData));

        public static final RegistryEntry<MenuType<DiskDriveMenu>> DISK_DRIVE = REGISTRY.register("disk_drive",
            () -> new MenuType<>(DiskDriveMenu::new, FeatureFlags.VANILLA_SET));

        public static final RegistryEntry<MenuType<PrinterMenu>> PRINTER = REGISTRY.register("printer",
            () -> new MenuType<>(PrinterMenu::new, FeatureFlags.VANILLA_SET));

        public static final RegistryEntry<MenuType<PrintoutMenu>> PRINTOUT = REGISTRY.register("printout",
            () -> new MenuType<>((i, c) -> PrintoutMenu.createRemote(i), FeatureFlags.VANILLA_SET));
    }

    static class ArgumentTypes {
        static final RegistrationHelper<ArgumentTypeInfo<?, ?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.COMMAND_ARGUMENT_TYPE);

        @SuppressWarnings("unchecked")
        private static <T extends ArgumentType<?>> void registerUnsafe(String name, Class<T> type, ArgumentTypeInfo<?, ?> serializer) {
            REGISTRY.register(name, () -> PlatformHelper.get().registerArgumentTypeInfo(type, (ArgumentTypeInfo<T, ?>) serializer));
        }

        private static <T extends ArgumentType<?>> void register(String name, Class<T> type, ArgumentTypeInfo<T, ?> serializer) {
            REGISTRY.register(name, () -> PlatformHelper.get().registerArgumentTypeInfo(type, serializer));
        }

        private static <T extends ArgumentType<?>> void register(String name, Class<T> type, T instance) {
            register(name, type, SingletonArgumentInfo.contextFree(() -> instance));
        }

        static {
            register("tracking_field", TrackingFieldArgumentType.class, TrackingFieldArgumentType.metric());
            register("computer", ComputerArgumentType.class, ComputerArgumentType.get());
            registerUnsafe("repeat", RepeatArgumentType.class, new RepeatArgumentType.Info());
        }
    }

    public static class LootItemConditionTypes {
        static final RegistrationHelper<LootItemConditionType> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.LOOT_CONDITION_TYPE);

        public static final RegistryEntry<LootItemConditionType> BLOCK_NAMED = REGISTRY.register("block_named",
            () -> new LootItemConditionType(MapCodec.unit(BlockNamedEntityLootCondition.INSTANCE)));

        public static final RegistryEntry<LootItemConditionType> PLAYER_CREATIVE = REGISTRY.register("player_creative",
            () -> new LootItemConditionType(MapCodec.unit(PlayerCreativeLootCondition.INSTANCE)));

        public static final RegistryEntry<LootItemConditionType> HAS_ID = REGISTRY.register("has_id",
            () -> new LootItemConditionType(MapCodec.unit(HasComputerIdLootCondition.INSTANCE)));
    }

    public static class RecipeSerializers {
        static final RegistrationHelper<RecipeSerializer<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.RECIPE_SERIALIZER);

        private static <T extends CustomRecipe> RegistryEntry<SimpleCraftingRecipeSerializer<T>> simple(String name, SimpleCraftingRecipeSerializer.Factory<T> factory) {
            return REGISTRY.register(name, () -> new SimpleCraftingRecipeSerializer<>(factory));
        }

        private static <T extends Recipe<?>> RegistryEntry<RecipeSerializer<T>> register(String name, MapCodec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> streamCodec) {
            return REGISTRY.register(name, () -> new BasicRecipeSerialiser<>(codec, streamCodec));
        }

        public static final RegistryEntry<RecipeSerializer<ImpostorShapedRecipe>> IMPOSTOR_SHAPED = REGISTRY.register("impostor_shaped", () -> CustomShapedRecipe.serialiser(ImpostorShapedRecipe::new));
        public static final RegistryEntry<RecipeSerializer<ImpostorShapelessRecipe>> IMPOSTOR_SHAPELESS = REGISTRY.register("impostor_shapeless", () -> CustomShapelessRecipe.serialiser(ImpostorShapelessRecipe::new));

        public static final RegistryEntry<RecipeSerializer<ConversionRecipe>> CONVERSION = REGISTRY.register("conversion", () -> CustomShapelessRecipe.serialiser(ConversionRecipe::new));

        public static final RegistryEntry<RecipeSerializer<TransformShapedRecipe>> TRANSFORM_SHAPED = register("transform_shaped", TransformShapedRecipe.CODEC, TransformShapedRecipe.STREAM_CODEC);
        public static final RegistryEntry<RecipeSerializer<TransformShapelessRecipe>> TRANSFORM_SHAPELESS = register("transform_shapeless", TransformShapelessRecipe.CODEC, TransformShapelessRecipe.STREAM_CODEC);

        public static final RegistryEntry<SimpleCraftingRecipeSerializer<ColourableRecipe>> DYEABLE_ITEM = simple("colour", ColourableRecipe::new);
        public static final RegistryEntry<SimpleCraftingRecipeSerializer<ClearColourRecipe>> DYEABLE_ITEM_CLEAR = simple("clear_colour", ClearColourRecipe::new);
        public static final RegistryEntry<SimpleCraftingRecipeSerializer<TurtleUpgradeRecipe>> TURTLE_UPGRADE = simple("turtle_upgrade", TurtleUpgradeRecipe::new);
        public static final RegistryEntry<SimpleCraftingRecipeSerializer<PocketComputerUpgradeRecipe>> POCKET_COMPUTER_UPGRADE = simple("pocket_computer_upgrade", PocketComputerUpgradeRecipe::new);
        public static final RegistryEntry<RecipeSerializer<PrintoutRecipe>> PRINTOUT = register("printout", PrintoutRecipe.CODEC, PrintoutRecipe.STREAM_CODEC);
        public static final RegistryEntry<SimpleCraftingRecipeSerializer<DiskRecipe>> DISK = simple("disk", DiskRecipe::new);
    }

    public static class RecipeFunctions {
        static final RegistrationHelper<RecipeFunction.Type<?>> REGISTRY = PlatformHelper.get().createRegistrationHelper(RecipeFunction.REGISTRY);

        private static <T extends RecipeFunction> RegistryEntry<RecipeFunction.Type<T>> register(String name, MapCodec<T> codec, StreamCodec<RegistryFriendlyByteBuf, T> streamCodec) {
            return REGISTRY.register(name, () -> new RecipeFunction.Type<>(codec, streamCodec));
        }

        public static final RegistryEntry<RecipeFunction.Type<CopyComponents>> COPY_COMPONENTS = register("copy_components", CopyComponents.CODEC, CopyComponents.STREAM_CODEC);
    }

    /** The attributes of turtles and pocket computers that upgrades change (#97). */
    public static class CarrierAttributes {
        static final RegistrationHelper<CarrierAttribute> REGISTRY = PlatformHelper.get().createRegistrationHelper(CarrierAttribute.REGISTRY);

        /** The longest a turtle action may take, in ticks. */
        private static final int MAX_TICKS = 1200;

        private static RegistryEntry<CarrierAttribute> register(String name, CarrierAttribute.Base base, double min, double max) {
            return REGISTRY.register(name, () -> new CarrierAttribute(base, min, max, true));
        }

        /** A base for turtles only, per tier; other carriers start from 0. */
        private static CarrierAttribute.Base turtle(IntSupplier normal, IntSupplier advanced, IntSupplier netherite) {
            return (kind, tier) -> kind != CarrierKind.TURTLE ? 0 : switch (tier) {
                case BASIC -> normal.getAsInt();
                case ADVANCED -> advanced.getAsInt();
                case NETHERITE -> netherite.getAsInt();
            };
        }

        public static final RegistryEntry<CarrierAttribute> ENERGY_CAPACITY = register("energy_capacity",
            turtle(() -> Config.turtleEnergyCapacity, () -> Config.advancedTurtleEnergyCapacity, () -> Config.netheriteTurtleEnergyCapacity), 0, Integer.MAX_VALUE);
        public static final RegistryEntry<CarrierAttribute> CHARGE_RATE = register("charge_rate",
            turtle(() -> Config.turtleMaxChargeRate, () -> Config.advancedTurtleMaxChargeRate, () -> Config.netheriteTurtleMaxChargeRate), 0, Integer.MAX_VALUE);
        public static final RegistryEntry<CarrierAttribute> DISCHARGE_RATE = register("discharge_rate",
            turtle(() -> Config.turtleMaxDischargeRate, () -> Config.advancedTurtleMaxDischargeRate, () -> Config.netheriteTurtleMaxDischargeRate), 0, Integer.MAX_VALUE);
        public static final RegistryEntry<CarrierAttribute> BURN_RATE = register("burn_rate",
            turtle(() -> Config.turtleBurnRate, () -> Config.advancedTurtleBurnRate, () -> Config.netheriteTurtleBurnRate), 0, Integer.MAX_VALUE);
        public static final RegistryEntry<CarrierAttribute> ENERGY_PER_MOVE = register("energy_per_move",
            turtle(() -> Config.turtleEnergyPerMove, () -> Config.advancedTurtleEnergyPerMove, () -> Config.netheriteTurtleEnergyPerMove), 0, Integer.MAX_VALUE);
        public static final RegistryEntry<CarrierAttribute> MOVE_TICKS = register("move_ticks",
            turtle(() -> Config.turtleMoveTicks, () -> Config.advancedTurtleMoveTicks, () -> Config.netheriteTurtleMoveTicks), 1, MAX_TICKS);
        public static final RegistryEntry<CarrierAttribute> TURN_TICKS = register("turn_ticks",
            turtle(() -> Config.turtleTurnTicks, () -> Config.advancedTurtleTurnTicks, () -> Config.netheriteTurtleTurnTicks), 1, MAX_TICKS);
        public static final RegistryEntry<CarrierAttribute> ACTION_TICKS = register("action_ticks",
            turtle(() -> Config.turtleActionTicks, () -> Config.advancedTurtleActionTicks, () -> Config.netheriteTurtleActionTicks), 1, MAX_TICKS);
        /** The module slots: two on every tier. */
        public static final RegistryEntry<CarrierAttribute> MODULE_SLOTS = register("module_slots",
            (kind, tier) -> 2, 0, 32);
    }

    /** The code upgrades run (#97). */
    public static class UpgradeHooks {
        static final RegistrationHelper<UpgradeHook> REGISTRY = PlatformHelper.get().createRegistrationHelper(UpgradeHook.REGISTRY);

        /** The mechanical hand's: the turtle has hands while it is fitted ({@link TurtleHands#present()}). */
        public static final RegistryEntry<UpgradeHook> HANDS = REGISTRY.register("hands", () -> new UpgradeHook() {
        });

        /** The crafting upgrade's: the carrier has a crafting grid while it is fitted. Only marks it. */
        public static final RegistryEntry<UpgradeHook> CRAFTING = REGISTRY.register("crafting", () -> new UpgradeHook() {
        });

        /** The player upgrade of pocket computers: lets them act on the player carrying them. Only marks it. */
        public static final RegistryEntry<UpgradeHook> PLAYER = REGISTRY.register("player", () -> new UpgradeHook() {
        });

        /** The charger upgrade of pocket computers: charges the player's items from their batteries. */
        public static final RegistryEntry<UpgradeHook> CHARGER = REGISTRY.register("charger", PocketCharging.Hook::new);
    }

    public static class Permissions {
        static final PermissionRegistry REGISTRY = PermissionRegistry.create();

        public static final Predicate<CommandSourceStack> PERMISSION_DUMP = REGISTRY.registerCommand("dump", UserLevel.OWNER_OP);
        public static final Predicate<CommandSourceStack> PERMISSION_SHUTDOWN = REGISTRY.registerCommand("shutdown", UserLevel.OWNER_OP);
        public static final Predicate<CommandSourceStack> PERMISSION_TURN_ON = REGISTRY.registerCommand("turn_on", UserLevel.OWNER_OP);
        public static final Predicate<CommandSourceStack> PERMISSION_TP = REGISTRY.registerCommand("tp", UserLevel.OP);
        public static final Predicate<CommandSourceStack> PERMISSION_TRACK = REGISTRY.registerCommand("track", UserLevel.OWNER_OP);
        public static final Predicate<CommandSourceStack> PERMISSION_QUEUE = REGISTRY.registerCommand("queue", UserLevel.ANYONE);
        public static final Predicate<CommandSourceStack> PERMISSION_VIEW = REGISTRY.registerCommand("view", UserLevel.OP);
        public static final Predicate<CommandSourceStack> PERMISSION_LOG = REGISTRY.registerCommand("log", UserLevel.OWNER_OP);
    }

    static class CreativeTabs {
        static final RegistrationHelper<CreativeModeTab> REGISTRY = PlatformHelper.get().createRegistrationHelper(Registries.CREATIVE_MODE_TAB);

        @SuppressWarnings("unused")
        private static final RegistryEntry<CreativeModeTab> TAB = REGISTRY.register("tab", () -> PlatformHelper.get().newCreativeModeTab()
            .icon(() -> new ItemStack(Items.COMPUTER_NORMAL.get()))
            .title(Component.translatable("itemGroup.cc_polyglot"))
            .displayItems((context, out) -> {
                out.accept(new ItemStack(Items.COMPUTER_NORMAL.get()));
                out.accept(new ItemStack(Items.COMPUTER_ADVANCED.get()));
                if (context.hasPermissions()) out.accept(new ItemStack(Items.COMPUTER_COMMAND.get()));
                // Turtles only without upgrades, as they are easy to equip (and the equipment and tool upgrades take any
                // suitable item, so their variants cannot all be listed); recipe mods still show them. Pocket computers
                // are harder to equip, so they come with every registered upgrade.
                out.accept(new ItemStack(Items.TURTLE_NORMAL.get()));
                out.accept(new ItemStack(Items.TURTLE_ADVANCED.get()));
                out.accept(new ItemStack(Items.TURTLE_NETHERITE.get()));
                addPocket(out, Items.POCKET_COMPUTER_NORMAL.get(), context.holders());
                addPocket(out, Items.POCKET_COMPUTER_ADVANCED.get(), context.holders());
                addPocket(out, Items.POCKET_COMPUTER_NETHERITE.get(), context.holders());

                out.accept(Items.WIRELESS_MODEM_NORMAL.get());
                out.accept(Items.WIRELESS_MODEM_ADVANCED.get());
                out.accept(Items.CABLE.get());
                out.accept(Items.WIRED_MODEM.get());
                out.accept(Items.WIRED_MODEM_FULL.get());
                out.accept(Items.REDSTONE_RELAY.get());

                out.accept(Items.MONITOR_NORMAL.get());
                out.accept(Items.MONITOR_ADVANCED.get());

                out.accept(Items.SPEAKER.get());
                out.accept(Items.TANK.get());
                out.accept(Items.MULTI_TANK.get());
                out.accept(Items.MECHANICAL_HAND.get());
                out.accept(Items.POCKET_CHARGER.get());

                out.accept(Items.PRINTER.get());
                out.accept(Items.PRINTED_PAGE.get());
                out.accept(Items.PRINTED_PAGES.get());
                out.accept(Items.PRINTED_BOOK.get());

                out.accept(Items.DISK_DRIVE.get());
                for (var colour = 0; colour < 16; colour++) {
                    out.accept(DataComponentUtil.createStack(Items.DISK.get(), net.minecraft.core.component.DataComponents.DYED_COLOR, new DyedItemColor(Colour.VALUES[colour].getHex(), false)));
                }
            })
            .build());
    }

    /**
     * Register any objects which don't have to be done on the main thread.
     */
    public static void register() {
        Blocks.REGISTRY.register();
        BlockEntities.REGISTRY.register();
        DataComponents.REGISTRY.register();
        Items.REGISTRY.register();
        TurtleUpgradeTypes.REGISTRY.register();
        PocketUpgradeTypes.REGISTRY.register();
        Menus.REGISTRY.register();
        ArgumentTypes.REGISTRY.register();
        LootItemConditionTypes.REGISTRY.register();
        RecipeSerializers.REGISTRY.register();
        RecipeFunctions.REGISTRY.register();
        CarrierAttributes.REGISTRY.register();
        UpgradeHooks.REGISTRY.register();
        Permissions.REGISTRY.register();
        CreativeTabs.REGISTRY.register();

        // Peripheral and block events are native: scripts cannot emit them with events.emit.
        Events.register(PeripheralEvents.class);
        Events.register(PocketEvents.class);
        Events.register(PlayerEvents.class);

        // Register bundled power providers
        CCPolyglotAPI.registerBundledRedstoneProvider(new DefaultBundledRedstoneProvider());
        CCPolyglotAPI.registerFuelHandler(new FurnaceFuelHandler());

        // The storage methods of items equipped on turtles.
        CCPolyglotAPI.registerGenericSource(new EquipmentInventoryMethods());
        CCPolyglotAPI.registerGenericSource(new EquipmentFluidMethods());
        CCPolyglotAPI.registerGenericSource(new EquipmentEnergyMethods());

        CCPolyglotAPI.registerAPIFactory(computer -> {
            var turtle = computer.getComponent(ComputerComponents.TURTLE);
            var metrics = Objects.requireNonNull(computer.getComponent(ServerComputer.METRICS));
            return turtle == null ? null : new TurtleAPI(metrics, (TurtleAccessInternal) turtle);
        });

        CCPolyglotAPI.registerAPIFactory(computer -> {
            var turtle = computer.getComponent(ComputerComponents.TURTLE);
            return turtle == null ? null : new CraftOSTurtleAPI((TurtleAccessInternal) turtle);
        });

        CCPolyglotAPI.registerAPIFactory(computer -> {
            var pocket = computer.getComponent(ComputerComponents.POCKET);
            return pocket == null ? null : new PocketAPI(pocket);
        });

        CCPolyglotAPI.registerAPIFactory(computer -> {
            var pocket = computer.getComponent(ComputerComponents.POCKET);
            return pocket == null ? null : new PlayerAPI(pocket);
        });

        CCPolyglotAPI.registerAPIFactory(computer -> {
            var admin = computer.getComponent(ComputerComponents.ADMIN_COMPUTER);
            return admin == null ? null : new CommandAPI(computer, admin);
        });

    }

    /**
     * Register any objects which must be done on the main thread.
     */
    public static void registerMainThread() {
        CauldronInteraction.WATER.map().put(Items.TURTLE_NORMAL.get(), TurtleItem.CAULDRON_INTERACTION);
        CauldronInteraction.WATER.map().put(Items.TURTLE_ADVANCED.get(), TurtleItem.CAULDRON_INTERACTION);
        CauldronInteraction.WATER.map().put(Items.TURTLE_NETHERITE.get(), TurtleItem.CAULDRON_INTERACTION);
    }

    /**
     * Register our peripherals.
     *
     * @param peripherals The object to register our peripheral capability/lookups with.
     */
    public static void registerPeripherals(BlockComponent<IPeripheral, Direction> peripherals) {
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.COMPUTER_NORMAL.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.COMPUTER_ADVANCED.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.TURTLE_NORMAL.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.TURTLE_ADVANCED.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.TURTLE_NETHERITE.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.SPEAKER.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.PRINTER.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.DISK_DRIVE.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.MONITOR_NORMAL.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.MONITOR_ADVANCED.get(), (b, d) -> b.peripheral());
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.WIRELESS_MODEM_NORMAL.get(), WirelessModemBlockEntity::getPeripheral);
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.WIRELESS_MODEM_ADVANCED.get(), WirelessModemBlockEntity::getPeripheral);
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.WIRED_MODEM_FULL.get(), WiredModemFullBlockEntity::getPeripheral);
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.CABLE.get(), CableBlockEntity::getPeripheral);
        peripherals.registerForBlockEntity(ModRegistry.BlockEntities.REDSTONE_RELAY.get(), (b, d) -> b.peripheral());

        peripherals.registerForBlockEntity(BlockEntityType.COMMAND_BLOCK, (b, d) -> Config.enableCommandBlock ? new CommandBlockPeripheral(b) : null);
    }

    public static void registerWiredElements(BlockComponent<WiredElement, Direction> wiredElements) {
        wiredElements.registerForBlockEntity(ModRegistry.BlockEntities.WIRED_MODEM_FULL.get(), (b, d) -> b.getElement());
        wiredElements.registerForBlockEntity(ModRegistry.BlockEntities.CABLE.get(), CableBlockEntity::getWiredElement);
    }

    /**
     * Register our custom {@link IMedia} implementations.
     *
     * @param media The object to register our media capabilities/lookups with.
     */
    public static void registerMedia(ItemComponent<IMedia> media) {
        media.registerForItems((s, c) -> MountMedia.COMPUTER,
            ModRegistry.Items.COMPUTER_NORMAL.get(), ModRegistry.Items.COMPUTER_ADVANCED.get(),
            ModRegistry.Items.TURTLE_NORMAL.get(), ModRegistry.Items.TURTLE_ADVANCED.get(), ModRegistry.Items.TURTLE_NETHERITE.get(),
            ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get()
        );
        media.registerForItems((s, c) -> MountMedia.DISK, ModRegistry.Items.DISK.get());
        media.registerFallback((stack, ctx) -> {
            if (stack.getItem() instanceof IMedia m) return m;
            if (stack.has(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE)) return RecordMedia.INSTANCE;
            return null;
        });
    }

    /**
     * An abstraction for registering capabilities/block lookups for blocks and block entities.
     *
     * @param <T> The type of the component.
     * @param <C> The context parameter to the component.
     */
    public interface BlockComponent<T, C extends @Nullable Object> {
        <B extends BlockEntity> void registerForBlockEntity(BlockEntityType<B> blockEntityType, BiFunction<? super B, C, @Nullable T> provider);
    }

    /**
     * An abstraction for registering capabilities/block lookups for items.
     *
     * @param <T> The type of the component.
     */
    public interface ItemComponent<T> {
        void registerForItems(BiFunction<ItemStack, @Nullable Void, @Nullable T> provider, ItemLike... items);

        void registerFallback(BiFunction<ItemStack, @Nullable Void, @Nullable T> provider);
    }

    private static void addPocket(CreativeModeTab.Output out, PocketComputerItem pocket, HolderLookup.Provider registries) {
        out.accept(new ItemStack(pocket));
        registries.lookupOrThrow(IPocketUpgrade.REGISTRY).listElements()
            .sorted(Comparator.comparing(x -> x.key().location()))
            .map(x -> DataComponentUtil.createStack(pocket, DataComponents.POCKET_MODULES.get(),
                PocketModuleContents.EMPTY.with(0, UpgradeData.ofDefault(x))))
            .forEach(out::accept);
    }
}
