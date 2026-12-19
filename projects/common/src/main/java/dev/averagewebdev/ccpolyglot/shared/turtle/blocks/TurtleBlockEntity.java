// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.blocks;

import com.mojang.authlib.GameProfile;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.api.component.ComputerComponents;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.AbstractComputerBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerState;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.computer.core.TerminalSize;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.container.BasicContainer;
import dev.averagewebdev.ccpolyglot.shared.peripheral.PeripheralEvents;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.BurnerContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.TurtleMenu;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Collections;

public class TurtleBlockEntity extends AbstractComputerBlockEntity implements BasicContainer {
    enum MoveState {
        NOT_MOVED,
        IN_PROGRESS,
        MOVED
    }

    // Sized by the tier, which a turtle keeps: it rises only as an item, and breaking a turtle drops its inventory.
    private final NonNullList<ItemStack> inventory;
    private final NonNullList<ItemStack> inventorySnapshot;
    private boolean inventoryChanged = false;

    private TurtleBrain brain = new TurtleBrain(this);
    private MoveState moveState = MoveState.NOT_MOVED;
    private @Nullable IPeripheral peripheral;

    private final CarrierTier tier;

    public TurtleBlockEntity(
        BlockEntityType<? extends TurtleBlockEntity> type, BlockPos pos, BlockState state, ComputerFamily family, CarrierTier tier
    ) {
        super(type, pos, state, family);
        this.tier = tier;
        var size = tier.inventorySize();
        inventory = NonNullList.withSize(size, ItemStack.EMPTY);
        inventorySnapshot = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    boolean hasMoved() {
        return moveState == MoveState.MOVED;
    }

    @Override
    protected ServerComputer createComputer(int id) {
        var computer = new ServerComputer((ServerLevel) getLevel(), getBlockPos(), ServerComputer.properties(id, getFamily())
            .label(getLabel())
            .terminalSize(new TerminalSize(Config.TURTLE_TERM_WIDTH, Config.TURTLE_TERM_HEIGHT))
            .storageCapacity(storageCapacity)
            .addComponent(ComputerComponents.TURTLE, brain)
        );
        brain.setupComputer(computer);
        return computer;
    }

    @Override
    protected void unload() {
        // A command running over several ticks (a dig, an item in use) ends with the turtle, without a result.
        if (!getLevel().isClientSide) brain.abortActive();
        if (!hasMoved()) {
            if (!getLevel().isClientSide) brain.getUpgradeSlots().unload();
            super.unload();
        }
    }

    @Override
    protected float getInteractRange() {
        return Container.DEFAULT_DISTANCE_BUFFER + 4;
    }

    @Override
    protected void serverTick() {
        super.serverTick();
        brain.update();
        if (inventoryChanged) {
            var computer = getServerComputer();
            if (computer != null) computer.queueEvent(new PeripheralEvents.TurtleInventory());
            inventoryChanged = false;
        }
    }

    protected void clientTick() {
        brain.update();
    }

    @Override
    protected void updateBlockState(ComputerState newState) {
    }

    @Override
    public void neighborChanged(BlockPos neighbour) {
        if (moveState == MoveState.NOT_MOVED) super.neighborChanged(neighbour);
    }

    public void notifyMoveStart() {
        if (moveState == MoveState.NOT_MOVED) moveState = MoveState.IN_PROGRESS;
    }

    public void notifyMoveEnd() {
        // MoveState.MOVED is final
        if (moveState == MoveState.IN_PROGRESS) moveState = MoveState.NOT_MOVED;
    }

    @Override
    public void loadServer(CompoundTag nbt, HolderLookup.Provider registries) {
        super.loadServer(nbt, registries);

        // Read inventory
        ContainerHelper.loadAllItems(nbt, inventory, registries);
        for (var i = 0; i < inventory.size(); i++) inventorySnapshot.set(i, inventory.get(i).copy());

        // Read state
        brain.readFromNBT(nbt, registries);
    }

    @Override
    public void saveAdditional(CompoundTag nbt, HolderLookup.Provider registries) {
        // Write inventory
        ContainerHelper.saveAllItems(nbt, inventory, registries);

        // Write brain
        brain.writeToNBT(nbt, registries);

        super.saveAdditional(nbt, registries);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput component) {
        super.applyImplicitComponents(component);

        var colour = component.get(DataComponents.DYED_COLOR);
        if (colour != null) brain.setColour(colour.rgb());

        brain.setOwnEnergy(component.getOrDefault(ModRegistry.DataComponents.FUEL.get(), 0));
        brain.getBurner().load(component.getOrDefault(ModRegistry.DataComponents.TURTLE_BURNER.get(), BurnerContents.EMPTY));
        brain.getUpgradeSlots().load(component.getOrDefault(ModRegistry.DataComponents.TURTLE_UPGRADES.get(), ItemContainerContents.EMPTY));
        brain.getModules().load(component.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY));
        brain.setOverlay(component.get(ModRegistry.DataComponents.OVERLAY.get()));
        brain.getHands().load(component.getOrDefault(ModRegistry.DataComponents.TURTLE_HANDS.get(), ItemContainerContents.EMPTY));
        brain.getCrafting().grid().load(component.getOrDefault(ModRegistry.DataComponents.TURTLE_CRAFTING.get(), ItemContainerContents.EMPTY));
    }

    @Override
    protected void collectSafeComponents(DataComponentMap.Builder builder) {
        super.collectSafeComponents(builder);

        builder.set(DataComponents.DYED_COLOR, brain.getColour() == -1 ? null : new DyedItemColor(brain.getColour(), false));
        builder.set(ModRegistry.DataComponents.OVERLAY.get(), brain.getOverlay());
        builder.set(ModRegistry.DataComponents.FUEL.get(), brain.getOwnEnergy());
        var burner = brain.getBurner().contents();
        builder.set(ModRegistry.DataComponents.TURTLE_BURNER.get(), burner.isEmpty() ? null : burner);
        var upgrades = brain.getUpgradeSlots().contents();
        builder.set(ModRegistry.DataComponents.TURTLE_UPGRADES.get(), upgrades.equals(ItemContainerContents.EMPTY) ? null : upgrades);
        var modules = brain.getModules().contents();
        builder.set(ModRegistry.DataComponents.TURTLE_MODULES.get(), modules.isEmpty() ? null : modules);
        var hands = brain.getHands().contents();
        builder.set(ModRegistry.DataComponents.TURTLE_HANDS.get(), hands.equals(ItemContainerContents.EMPTY) ? null : hands);
        var crafting = brain.getCrafting().grid().contents();
        builder.set(ModRegistry.DataComponents.TURTLE_CRAFTING.get(), crafting.equals(ItemContainerContents.EMPTY) ? null : crafting);
    }

    @Override
    @Deprecated
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(TurtleBrain.NBT_COLOUR);
        tag.remove(TurtleBrain.NBT_FUEL);
        tag.remove(TurtleBrain.NBT_BURNER);
        tag.remove(TurtleBrain.NBT_UPGRADE_SLOTS);
        tag.remove(TurtleBrain.NBT_MODULES);
        tag.remove(TurtleBrain.NBT_OVERLAY);
        tag.remove(TurtleBrain.NBT_HANDS);
        tag.remove(TurtleBrain.NBT_CRAFTING);
    }

    /**
     * The turtle's tier, which its upgrade slots, inventory and attributes start from.
     *
     * @return Its tier.
     */
    public CarrierTier getTier() {
        return tier;
    }

        public Direction getDirection() {
        return getBlockState().getValue(TurtleBlock.FACING);
    }

    public void setDirection(Direction dir) {
        if (dir.getAxis() == Direction.Axis.Y) dir = Direction.NORTH;
        getLevel().setBlockAndUpdate(worldPosition, getBlockState().setValue(TurtleBlock.FACING, dir));

        updateRedstone();
        updateInputsImmediately();

        onTileEntityChange();
    }

    /**
     * The item in one of the turtle's hands, as the client draws it.
     *
     * @param hand The hand.
     * @return Its item.
     */
    public ItemStack getHandItem(TurtleSide hand) {
        return brain.getHands().get(hand);
    }

    /**
     * The number of module slots, as the client draws them.
     *
     * @return The number of module slots.
     */
    public int getModuleSlots() {
        return brain.getModuleSlots();
    }

    /**
     * The item of the module in a slot, as the client draws it.
     *
     * @param slot The slot.
     * @return Its item, empty for an empty slot.
     */
    public ItemStack getModuleItem(int slot) {
        var module = brain.getModules().get(slot);
        return module == null ? ItemStack.EMPTY : module.item();
    }

    /**
     * The item of the module worn on the back, as the client draws it.
     *
     * @return Its item, empty for none.
     */
    public ItemStack getBackModuleItem() {
        var slot = brain.getBackModule();
        return slot < 0 ? ItemStack.EMPTY : getModuleItem(slot);
    }

    public int getColour() {
        return brain.getColour();
    }

    public @Nullable TurtleOverlay getOverlay() {
        var overlay = brain.getOverlay();
        return overlay == null ? null : overlay.value();
    }

    public ITurtleAccess getAccess() {
        return brain;
    }

    public Vec3 getRenderOffset(float f) {
        return brain.getRenderOffset(f);
    }

    public float getRenderYaw(float f) {
        return brain.getVisualYaw(f);
    }

    public float getToolRenderAngle(TurtleSide side, float f) {
        return brain.getToolRenderAngle(side, f);
    }

    void setOwningPlayer(GameProfile player) {
        brain.setOwningPlayer(player);
        onTileEntityChange();
    }

    // IInventory

    @Override
    public NonNullList<ItemStack> getItems() {
        return inventory;
    }

    public ItemStack getItemSnapshot(int slot) {
        return slot >= 0 && slot < inventorySnapshot.size() ? inventorySnapshot.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public void setChanged() {
        super.setChanged();

        for (var slot = 0; slot < getContainerSize(); slot++) {
            var item = getItem(slot);
            if (ItemStack.matches(item, inventorySnapshot.get(slot))) continue;

            inventoryChanged = true;
            inventorySnapshot.set(slot, item.copy());
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return isUsable(player);
    }

    public void onTileEntityChange() {
        super.setChanged();
    }

    // Networking stuff

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var nbt = super.getUpdateTag(registries);
        brain.writeDescription(nbt, registries);
        return nbt;
    }

    @Override
    public void loadClient(CompoundTag nbt, HolderLookup.Provider registries) {
        super.loadClient(nbt, registries);
        brain.readDescription(nbt, registries);
    }

    // Privates

    public int getEnergyCapacity() {
        return brain.getAttributes().getInt(ModRegistry.CarrierAttributes.ENERGY_CAPACITY.get());
    }

    public void transferStateFrom(TurtleBlockEntity copy) {
        super.transferStateFrom(copy);
        Collections.copy(inventory, copy.inventory);
        Collections.copy(inventorySnapshot, copy.inventorySnapshot);
        inventoryChanged = copy.inventoryChanged;
        brain = copy.brain;
        brain.setOwner(this);

        // Mark the other turtle as having moved, and so its peripheral is dead.
        copy.moveState = MoveState.MOVED;
        PlatformHelper.get().invalidateComponent(this);
    }

    @Nullable
    public IPeripheral peripheral() {
        if (hasMoved()) return null;
        if (peripheral != null) return peripheral;
        return peripheral = new TurtlePeripheral(this);
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return TurtleMenu.ofBrain(id, inventory, brain);
    }
}
