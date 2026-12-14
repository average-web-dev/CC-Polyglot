// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import com.mojang.authlib.GameProfile;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.TaskCompletion;
import dev.averagewebdev.ccpolyglot.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.core.apis.events.CoreEvents;
import dev.averagewebdev.ccpolyglot.core.computer.ComputerSide;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.impl.AbstractUpgradeHolder;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.BurnerContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.TurtleBurner;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.container.InventoryDelegate;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.GenericTurtleTool;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttributeValues;
import dev.averagewebdev.ccpolyglot.shared.util.BlockEntityHelpers;
import dev.averagewebdev.ccpolyglot.shared.util.DirectionUtil;
import dev.averagewebdev.ccpolyglot.shared.util.Holiday;
import dev.averagewebdev.ccpolyglot.shared.util.NBTUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.TimeUnit;

import static dev.averagewebdev.ccpolyglot.shared.util.WaterloggableHelpers.WATERLOGGED;

public class TurtleBrain implements TurtleAccessInternal {
    private static final Logger LOG = LoggerFactory.getLogger(TurtleBrain.class);

    public static final String NBT_FUEL = "Fuel";
    public static final String NBT_OVERLAY = "Overlay";
    public static final String NBT_COLOUR = "Color";
    public static final String NBT_LEFT_UPGRADE = "LeftUpgrade";
    public static final String NBT_RIGHT_UPGRADE = "RightUpgrade";
    private static final String NBT_CHARGE_RATES = "ChargeRates";
    private static final String NBT_DISCHARGE_RATES = "DischargeRates";
    private static final String NBT_FLUID_FILL_RATES = "FluidFillRates";
    private static final String NBT_FLUID_DRAIN_RATES = "FluidDrainRates";

    private static final String NBT_SLOT = "Slot";
    public static final String NBT_BURNER = "Burner";
    public static final String NBT_UPGRADE_SLOTS = "Upgrades";
    private static final String NBT_BURNER_FEEDER = "BurnerFeeder";

    /** How long an animation takes when nothing says otherwise (the client before the first description). */
    private static final int DEFAULT_ANIM_DURATION = 8;

    private TurtleBlockEntity owner;
    private @Nullable GameProfile owningPlayer;

    private final Container inventory = (InventoryDelegate) () -> owner;

    /**
     * Guards {@link #commandQueue} and {@link #watchedKernel}: processes queue commands on their own threads, the
     * turtle's tick takes them on the server thread, and a {@link QueueWatcher} drops them on the kernel's.
     */
    private final Object queueLock = new Object();
    private final Queue<TurtleCommandQueueEntry> commandQueue = new ArrayDeque<>();
    private @Nullable Kernel watchedKernel;

    private final Map<TurtleSide, UpgradeHolder> upgrades = new EnumMap<>(TurtleSide.class);

    private int selectedSlot = 0;
    private final TurtleBurner burner = new TurtleBurner(this, () -> owner.onTileEntityChange(), this::queueEvent);
    private final TurtleEnergy energy = new TurtleEnergy(this);
    private final TurtleUpgradeSlots upgradeSlots = new TurtleUpgradeSlots(this);
    // Battery items written by the energy's tick reach clients at most this often (#133), other changes at once.
    private static final int BATTERY_SYNC_INTERVAL = 20;
    private boolean quietUpgradeChange;
    private boolean upgradeSyncPending;
    private long lastUpgradeSync;
    // Per-(turtle-relative-)side Forge Energy I/O rates in FE/t; 0 disables that direction on that side.
    // Charging is unlimited by default (turtles accept energy out of the box), discharging is off.
    private final int[] chargeRate = newRates(Config.turtleDefaultChargeRate);
    private final int[] dischargeRate = newRates(Config.turtleDefaultDischargeRate);
    // Per equipped tank (left, right) and turtle-relative side: the mB/t neighbours may put in / take out.
    private final int[] fluidFillRate = newFluidRates(Config.turtleDefaultFluidFillRate);
    private final int[] fluidDrainRate = newFluidRates(Config.turtleDefaultFluidDrainRate);
    private int colourHex = -1;
    private @Nullable Holder<TurtleOverlay> overlay = null;

    private TurtleAnimation animation = TurtleAnimation.NONE;
    private int animationProgress = 0;
    private int animationDuration = DEFAULT_ANIM_DURATION;
    private boolean animationHoldsQueue = true;

    /**
     * The command running over several ticks, its queue entry, and one a command started in this tick. Only the
     * server thread touches them; {@link #abortRequest} (the entry to abort) is set by a {@link QueueWatcher} on the kernel's thread.
     */
    private @Nullable ActiveCommand active;
    private volatile @Nullable TurtleCommandQueueEntry activeEntry;
    private @Nullable ActiveCommand starting;
    private volatile @Nullable TurtleCommandQueueEntry abortRequest;
    private int lastAnimationProgress = 0;

    @Nullable
    TurtlePlayer cachedPlayer;

    public TurtleBrain(TurtleBlockEntity turtle) {
        owner = turtle;
    }

    public void setOwner(TurtleBlockEntity owner) {
        this.owner = owner;
    }

    public TurtleBlockEntity getOwner() {
        return owner;
    }

    @Override
    public ComputerFamily getFamily() {
        return owner.getFamily();
    }

    @Override
    public TurtleBurner getBurner() {
        return burner;
    }

    private void queueEvent(Record event) {
        var computer = owner.getServerComputer();
        if (computer != null) computer.queueEvent(event);
    }

    @Override
    public TurtleUpgradeSlots getUpgradeSlots() {
        return upgradeSlots;
    }

    @Override
    public CarrierAttributeValues getAttributes() {
        return upgradeSlots.attributes();
    }

    /** An upgrade slot changed: what is over a lower capacity is lost; save the turtle. */
    void upgradeSlotsChanged() {
        energy.clampOwn();
        owner.onTileEntityChange();
    }

    public void setupComputer(ServerComputer computer) {
        for (var side : TurtleSide.values()) {
            computer.setPeripheral(toDirection(side), getPeripheral(side));
        }
    }

    public void update() {
        var world = getLevel();
        if (!world.isClientSide) {
            // Advance movement
            updateCommands();

            // The block may have been broken while the command was executing (for instance, if a block explodes
            // when being mined). If so, abort.
            if (owner.isRemoved()) return;

            if (energy.tick()) owner.onTileEntityChange();
            if (upgradeSyncPending && world.getGameTime() - lastUpgradeSync >= BATTERY_SYNC_INTERVAL) {
                upgradeSyncPending = false;
                lastUpgradeSync = world.getGameTime();
                BlockEntityHelpers.updateBlock(owner);
            }

            // Actively push energy out of any side with a discharge rate (FE doesn't flow on its own).
            pushEnergy(world);

            burner.tick();
            upgradeSlots.tick();
        }

        // Advance animation
        updateAnimation();

        // Advance upgrades
        for (var side : TurtleSide.values()) {
            var upgrade = upgrades.get(side);
            if (upgrade != null) upgrade.getUpgrade().update(this, side);
        }
    }

    /**
     * Read common data for saving and client synchronisation.
     *
     * @param nbt        The tag to read from
     * @param registries The current registries.
     */
    private void readCommon(CompoundTag nbt, HolderLookup.Provider registries) {
        // Read fields
        colourHex = nbt.contains(NBT_COLOUR) ? nbt.getInt(NBT_COLOUR) : -1;
        energy.setOwn(nbt.contains(NBT_FUEL) ? nbt.getInt(NBT_FUEL) : 0);
        readRates(nbt, NBT_CHARGE_RATES, chargeRate, Config.turtleDefaultChargeRate);
        readRates(nbt, NBT_DISCHARGE_RATES, dischargeRate, Config.turtleDefaultDischargeRate);
        readRates(nbt, NBT_FLUID_FILL_RATES, fluidFillRate, Config.turtleDefaultFluidFillRate);
        readRates(nbt, NBT_FLUID_DRAIN_RATES, fluidDrainRate, Config.turtleDefaultFluidDrainRate);
        overlay = nbt.contains(NBT_OVERLAY) ? NBTUtil.decodeFrom(TurtleOverlay.CODEC, registries, nbt, NBT_OVERLAY) : null;

        // Read upgrades
        setUpgradeDirect(TurtleSide.LEFT, NBTUtil.decodeFrom(TurtleUpgrades.instance().upgradeDataCodec(), registries, nbt, NBT_LEFT_UPGRADE));
        setUpgradeDirect(TurtleSide.RIGHT, NBTUtil.decodeFrom(TurtleUpgrades.instance().upgradeDataCodec(), registries, nbt, NBT_RIGHT_UPGRADE));
    }

    private void writeCommon(CompoundTag nbt, HolderLookup.Provider registries) {
        nbt.putInt(NBT_FUEL, energy.ownForSave());
        nbt.putIntArray(NBT_CHARGE_RATES, chargeRate.clone());
        nbt.putIntArray(NBT_DISCHARGE_RATES, dischargeRate.clone());
        nbt.putIntArray(NBT_FLUID_FILL_RATES, fluidFillRate.clone());
        nbt.putIntArray(NBT_FLUID_DRAIN_RATES, fluidDrainRate.clone());
        if (colourHex != -1) nbt.putInt(NBT_COLOUR, colourHex);
        if (overlay != null) NBTUtil.encodeTo(TurtleOverlay.CODEC, registries, nbt, NBT_OVERLAY, overlay);

        // Write upgrades
        NBTUtil.encodeTo(TurtleUpgrades.instance().upgradeDataCodec(), registries, nbt, NBT_LEFT_UPGRADE, getUpgradeWithData(TurtleSide.LEFT));
        NBTUtil.encodeTo(TurtleUpgrades.instance().upgradeDataCodec(), registries, nbt, NBT_RIGHT_UPGRADE, getUpgradeWithData(TurtleSide.RIGHT));
    }

    public void readFromNBT(CompoundTag nbt, HolderLookup.Provider registries) {
        readCommon(nbt, registries);

        // Read state
        selectedSlot = nbt.getInt(NBT_SLOT);
        var burnerContents = NBTUtil.decodeFrom(BurnerContents.CODEC, registries, nbt, NBT_BURNER);
        burner.load(burnerContents == null ? BurnerContents.EMPTY : burnerContents);
        var upgradeContents = NBTUtil.decodeFrom(ItemContainerContents.CODEC, registries, nbt, NBT_UPGRADE_SLOTS);
        upgradeSlots.load(upgradeContents == null ? ItemContainerContents.EMPTY : upgradeContents);
        if (nbt.contains(NBT_BURNER_FEEDER, Tag.TAG_STRING)) {
            var feeder = nbt.getString(NBT_BURNER_FEEDER).equals("left") ? TurtleSide.LEFT : TurtleSide.RIGHT;
            burner.restoreFeed(feeder);
        }

        // Read owner
        if (nbt.contains("Owner", Tag.TAG_COMPOUND)) {
            var owner = nbt.getCompound("Owner");
            owningPlayer = new GameProfile(
                new UUID(owner.getLong("UpperId"), owner.getLong("LowerId")),
                owner.getString("Name")
            );
        } else {
            owningPlayer = null;
        }
    }

    public void writeToNBT(CompoundTag nbt, HolderLookup.Provider registries) {
        writeCommon(nbt, registries);

        // Write state
        nbt.putInt(NBT_SLOT, selectedSlot);
        var burnerContents = burner.contents();
        if (!burnerContents.isEmpty()) NBTUtil.encodeTo(BurnerContents.CODEC, registries, nbt, NBT_BURNER, burnerContents);
        var upgradeContents = upgradeSlots.contents();
        if (!upgradeContents.equals(ItemContainerContents.EMPTY)) NBTUtil.encodeTo(ItemContainerContents.CODEC, registries, nbt, NBT_UPGRADE_SLOTS, upgradeContents);
        var feeder = burner.getFeeder();
        if (feeder != null) nbt.putString(NBT_BURNER_FEEDER, feeder == TurtleSide.LEFT ? "left" : "right");

        // Write owner
        if (owningPlayer != null) {
            var owner = new CompoundTag();
            nbt.put("Owner", owner);

            owner.putLong("UpperId", owningPlayer.getId().getMostSignificantBits());
            owner.putLong("LowerId", owningPlayer.getId().getLeastSignificantBits());
            owner.putString("Name", owningPlayer.getName());
        }
    }

    public void readDescription(CompoundTag nbt, HolderLookup.Provider registries) {
        readCommon(nbt, registries);

        // Animation
        var anim = TurtleAnimation.values()[nbt.getInt("Animation")];
        if (anim != animation &&
            anim != TurtleAnimation.WAIT &&
            anim != TurtleAnimation.SHORT_WAIT &&
            anim != TurtleAnimation.NONE) {
            animation = anim;
            animationDuration = Math.max(1, nbt.getInt("AnimationTicks"));
            animationProgress = 0;
            lastAnimationProgress = 0;
        }
    }

    public void writeDescription(CompoundTag nbt, HolderLookup.Provider registries) {
        writeCommon(nbt, registries);
        nbt.putInt("Animation", animation.ordinal());
        nbt.putInt("AnimationTicks", animationDuration);
    }

    @Override
    public Level getLevel() {
        return owner.getLevel();
    }

    @Override
    public BlockPos getPosition() {
        return owner.getBlockPos();
    }

    @Override
    public boolean isRemoved() {
        return owner.isRemoved();
    }

    @Override
    public boolean teleportTo(Level world, BlockPos pos) {
        if (world.isClientSide || getLevel().isClientSide) {
            throw new UnsupportedOperationException("Cannot teleport on the client");
        }

        // Cache info about the old turtle (so we don't access this after we delete ourselves)
        var oldWorld = getLevel();
        var oldOwner = owner;
        var oldPos = owner.getBlockPos();
        var oldBlock = owner.getBlockState();

        if (oldWorld == world && oldPos.equals(pos)) {
            // Teleporting to the current position is a no-op
            return true;
        }

        // Ensure the chunk is loaded
        if (!world.isLoaded(pos)) return false;

        // Ensure we're inside the world border
        if (!world.getWorldBorder().isWithinBounds(pos)) return false;

        var existingFluid = world.getBlockState(pos).getFluidState();
        var newState = oldBlock
            // We only mark this as waterlogged when travelling into a source block. This prevents us from spreading
            // fluid by creating a new source when moving into a block, causing the next block to be almost full and
            // then moving into that.
            .setValue(WATERLOGGED, existingFluid.is(FluidTags.WATER) && existingFluid.isSource());

        oldOwner.notifyMoveStart();

        try {
            // We use Block.UPDATE_CLIENTS here to ensure that neighbour updates caused in Block.updateNeighbourShapes
            // are sent to the client. We want to avoid doing a full block update until the turtle state is copied over.
            if (world.setBlock(pos, newState, Block.UPDATE_CLIENTS)) {
                var block = world.getBlockState(pos).getBlock();
                if (block == oldBlock.getBlock()) {
                    var newTile = world.getBlockEntity(pos);
                    if (newTile instanceof TurtleBlockEntity newTurtle) {
                        // Copy the old turtle state into the new turtle
                        newTurtle.transferStateFrom(oldOwner);

                        // Remove the old turtle
                        oldWorld.removeBlock(oldPos, false);

                        // Make sure everybody knows about it
                        newTurtle.updateRedstone();
                        newTurtle.updateInputsImmediately();
                        return true;
                    }
                }

                // Something went wrong, remove the newly created turtle
                world.removeBlock(pos, false);
            }
        } finally {
            // whatever happens, unblock old turtle in case it's still in world
            oldOwner.notifyMoveEnd();
        }

        return false;
    }

    public Vec3 getVisualPosition(float f) {
        var offset = getRenderOffset(f);
        var pos = owner.getBlockPos();
        return new Vec3(
            pos.getX() + 0.5 + offset.x,
            pos.getY() + 0.5 + offset.y,
            pos.getZ() + 0.5 + offset.z
        );
    }

    public float getVisualYaw(float f) {
        var yaw = getDirection().toYRot();
        switch (animation) {
            case TURN_LEFT -> {
                yaw += 90.0f * (1.0f - getAnimationFraction(f));
                if (yaw >= 360.0f) {
                    yaw -= 360.0f;
                }
            }
            case TURN_RIGHT -> {
                yaw += -90.0f * (1.0f - getAnimationFraction(f));
                if (yaw < 0.0f) {
                    yaw += 360.0f;
                }
            }
            default -> {
            }
        }
        return yaw;
    }

    @Override
    public Direction getDirection() {
        return owner.getDirection();
    }

    @Override
    public void setDirection(Direction dir) {
        owner.setDirection(dir);
    }

    @Override
    public int getSelectedSlot() {
        return selectedSlot;
    }

    @Override
    public void setSelectedSlot(int slot) {
        if (getLevel().isClientSide) throw new UnsupportedOperationException("Cannot set the slot on the client");

        if (slot >= 0 && slot < owner.getContainerSize()) {
            selectedSlot = slot;
            owner.onTileEntityChange();
        }
    }

    @Override
    public Container getInventory() {
        return inventory;
    }

    @Override
    public boolean isEnergyNeeded() {
        return Config.turtlesNeedFuel;
    }

    @Override
    public int getEnergyLevel() {
        return energy.level();
    }

    @Override
    public void setEnergyLevel(int level) {
        energy.setLevel(level);
        owner.onTileEntityChange();
    }

    @Override
    public int getEnergyCapacity() {
        return energy.capacity();
    }

    @Override
    public int getMaxChargeRate() {
        return energy.maxChargeRate();
    }

    @Override
    public int getMaxDischargeRate() {
        return energy.maxDischargeRate();
    }

    @Override
    public boolean consumeEnergy(int fuel) {
        if (getLevel().isClientSide) throw new UnsupportedOperationException("Cannot consume fuel on the client");

        var consumption = Math.max(fuel, 0);
        if (energy.extract(consumption, true, false) < consumption) return false;
        energy.extract(consumption, false, false);
        owner.onTileEntityChange();
        return true;
    }

    @Override
    public void addEnergy(int fuel) {
        if (getLevel().isClientSide) throw new UnsupportedOperationException("Cannot add fuel on the client");

        energy.receive(Math.max(fuel, 0), false, false);
        owner.onTileEntityChange();
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        var accepted = energy.receive(Math.max(amount, 0), simulate, true);
        if (!simulate && accepted > 0) owner.onTileEntityChange();
        return accepted;
    }

    @Override
    public int extractEnergy(int amount, boolean simulate) {
        var given = energy.extract(Math.max(amount, 0), simulate, true);
        if (!simulate && given > 0) owner.onTileEntityChange();
        return given;
    }

    @Override
    public TurtleEnergy getEnergy() {
        return energy;
    }

    /**
     * The turtle's own energy, without its batteries: what its item keeps.
     *
     * @return The energy in FE.
     */
    public int getOwnEnergy() {
        return energy.ownForSave();
    }

    /**
     * Set the turtle's own energy, without its batteries: from its item.
     *
     * @param level The energy in FE.
     */
    public void setOwnEnergy(int level) {
        energy.setOwn(level);
        owner.onTileEntityChange();
    }

    @Nullable AbstractUpgradeHolder<ITurtleUpgrade> upgradeHolder(TurtleSide side) {
        return upgrades.get(side);
    }

    /** Write a battery's item changed by {@link TurtleEnergy}, and send it to clients a little later. */
    void setBatteryItem(TurtleSide side, ItemStack stack) {
        var holder = upgrades.get(side);
        if (holder == null) return;
        quietUpgradeChange = true;
        try {
            holder.getHandle().setItem(stack);
        } finally {
            quietUpgradeChange = false;
        }
    }

    @Override
    public int getChargeRate(ComputerSide side) {
        return chargeRate[side.ordinal()];
    }

    @Override
    public void setChargeRate(ComputerSide side, int rate) {
        chargeRate[side.ordinal()] = Math.max(0, rate);
        owner.onTileEntityChange();
    }

    @Override
    public int getDischargeRate(ComputerSide side) {
        return dischargeRate[side.ordinal()];
    }

    @Override
    public void setDischargeRate(ComputerSide side, int rate) {
        dischargeRate[side.ordinal()] = Math.max(0, rate);
        owner.onTileEntityChange();
    }

    /** Push energy out of every side with a discharge rate into the neighbouring block, up to that side's FE/t. */
    private void pushEnergy(Level world) {
        var facing = getDirection();
        var pos = getPosition();
        for (var side : ComputerSide.values()) {
            var rate = Math.min(dischargeRate[side.ordinal()], getMaxDischargeRate());
            var available = rate <= 0 ? 0 : extractEnergy(rate, true);
            if (available <= 0) continue;
            var dir = DirectionUtil.toWorld(facing, side);
            var handle = PlatformHelper.get().getEnergyStorage(world, pos.relative(dir), dir.getOpposite());
            if (handle == null) continue;
            var moved = handle.receiveEnergy(available, false);
            if (moved > 0) extractEnergy(Math.min(moved, available), false);
        }
    }

    @Override
    public int getFluidFillRate(TurtleSide tank, ComputerSide side) {
        return fluidFillRate[fluidIndex(tank, side)];
    }

    @Override
    public void setFluidFillRate(TurtleSide tank, ComputerSide side, int rate) {
        fluidFillRate[fluidIndex(tank, side)] = Math.max(0, rate);
        owner.onTileEntityChange();
    }

    @Override
    public int getFluidDrainRate(TurtleSide tank, ComputerSide side) {
        return fluidDrainRate[fluidIndex(tank, side)];
    }

    @Override
    public void setFluidDrainRate(TurtleSide tank, ComputerSide side, int rate) {
        fluidDrainRate[fluidIndex(tank, side)] = Math.max(0, rate);
        owner.onTileEntityChange();
    }

    private static int fluidIndex(TurtleSide tank, ComputerSide side) {
        return tank.ordinal() * ComputerSide.COUNT + side.ordinal();
    }

    private void resetFluidRates(TurtleSide tank) {
        var from = tank.ordinal() * ComputerSide.COUNT;
        Arrays.fill(fluidFillRate, from, from + ComputerSide.COUNT, Config.turtleDefaultFluidFillRate);
        Arrays.fill(fluidDrainRate, from, from + ComputerSide.COUNT, Config.turtleDefaultFluidDrainRate);
    }

    private static int[] newFluidRates(int value) {
        var rates = new int[TurtleSide.values().length * ComputerSide.COUNT];
        Arrays.fill(rates, value);
        return rates;
    }

    private static int[] newRates(int value) {
        var rates = new int[ComputerSide.COUNT];
        Arrays.fill(rates, value);
        return rates;
    }

    private static void readRates(CompoundTag nbt, String key, int[] into, int defaultRate) {
        var stored = nbt.contains(key) ? nbt.getIntArray(key) : null;
        for (var i = 0; i < into.length; i++) {
            into[i] = stored != null && i < stored.length ? Math.max(0, stored[i]) : defaultRate;
        }
    }

    @Override
    public MethodResult executeCommand(TurtleCommand command) throws ScriptException {
        if (getLevel().isClientSide) throw new UnsupportedOperationException("Cannot run commands on the client");

        var computer = owner.getServerComputer();
        if (computer == null) throw new ScriptException("Turtle is not running");

        var kernel = computer.kernel();
        var pid = kernel == null ? Kernel.ROOT : kernel.caller();
        // Queue the command and await its completion through the standard task_complete continuation: the
        // turtle's update tick runs the command and fires task_complete for this id (see updateCommands).
        var taskId = computer.getUniqueTaskId();
        synchronized (queueLock) {
            if (commandQueue.size() > 16) throw ScriptError.state(TurtleErrorCodes.BUSY, "Too many ongoing turtle commands").exception();
            if (kernel != null && kernel != watchedKernel) {
                watchedKernel = kernel;
                kernel.addWatcher(new QueueWatcher(kernel));
            }
            commandQueue.offer(new TurtleCommandQueueEntry(taskId, command, kernel, pid));
        }
        return TaskCompletion.await(taskId);
    }

    /** Drops the commands a process queued and that have not started when it ends; all of them when the kernel closes. */
    private final class QueueWatcher implements Kernel.ProcessWatcher {
        private final Kernel kernel;

        QueueWatcher(Kernel kernel) {
            this.kernel = kernel;
        }

        @Override
        public void ended(int pid) {
            synchronized (queueLock) {
                commandQueue.removeIf(entry -> entry.kernel() == kernel && entry.pid() == pid);
            }
            var running = activeEntry;
            if (running != null && running.kernel() == kernel && running.pid() == pid) abortRequest = running;
        }

        @Override
        public void closed() {
            var running = activeEntry;
            if (running != null && running.kernel() == kernel) abortRequest = running;
            synchronized (queueLock) {
                commandQueue.removeIf(entry -> entry.kernel() == kernel);
                if (watchedKernel == kernel) watchedKernel = null;
            }
            kernel.removeWatcher(this);
        }
    }

    @Override
    public void playAnimation(TurtleAnimation animation) {
        if (getLevel().isClientSide) throw new UnsupportedOperationException("Cannot play animations on the client");

        this.animation = animation;
        animationDuration = animationTicks(animation);
        animationHoldsQueue = true;
        if (this.animation == TurtleAnimation.SHORT_WAIT) {
            animationProgress = animationDuration / 2;
            lastAnimationProgress = animationDuration / 2;
        } else {
            animationProgress = 0;
            lastAnimationProgress = 0;
        }
        BlockEntityHelpers.updateBlock(owner);
    }

    /**
     * How long an animation takes on this turtle, from its attributes.
     *
     * @param animation The animation.
     * @return Its length in ticks, at least 1.
     */
    private int animationTicks(TurtleAnimation animation) {
        var attribute = switch (animation) {
            case MOVE_FORWARD, MOVE_BACK, MOVE_UP, MOVE_DOWN -> ModRegistry.CarrierAttributes.MOVE_TICKS;
            case TURN_LEFT, TURN_RIGHT -> ModRegistry.CarrierAttributes.TURN_TICKS;
            default -> ModRegistry.CarrierAttributes.ACTION_TICKS;
        };
        return Math.max(1, getAttributes().getInt(attribute.get()));
    }

    /**
     * Play an animation which only shows what the turtle does: unlike {@link #playAnimation}, the next command does not
     * wait for it to end. A dig takes its own time (see {@link TimedDig}), so its swing does not add to it.
     *
     * @param animation The animation to play.
     */
    public void playCosmeticAnimation(TurtleAnimation animation) {
        playAnimation(animation);
        animationHoldsQueue = false;
    }

    public @Nullable Holder<TurtleOverlay> getOverlay() {
        return overlay;
    }

    public void setOverlay(@Nullable Holder<TurtleOverlay> overlay) {
        if (!Objects.equals(this.overlay, overlay)) {
            this.overlay = overlay;
            BlockEntityHelpers.updateBlock(owner);
        }
    }

    @Override
    public void setColour(int colour) {
        if (colour >= 0 && colour <= 0xFFFFFF) {
            if (colourHex != colour) {
                colourHex = colour;
                BlockEntityHelpers.updateBlock(owner);
            }
        } else if (colourHex != -1) {
            colourHex = -1;
            BlockEntityHelpers.updateBlock(owner);
        }
    }

    @Override
    public int getColour() {
        return colourHex;
    }

    public void setOwningPlayer(GameProfile profile) {
        owningPlayer = profile;
    }

    @Nullable
    @Override
    public GameProfile getOwningPlayer() {
        return owningPlayer;
    }

    @Override
    public @Nullable ITurtleUpgrade getUpgrade(TurtleSide side) {
        var upgrade = upgrades.get(side);
        return upgrade == null ? null : upgrade.getUpgrade();
    }

    @Override
    public @Nullable UpgradeData<ITurtleUpgrade> getUpgradeWithData(TurtleSide side) {
        var upgrade = upgrades.get(side);
        return upgrade == null ? null : upgrade.getUpgradeData();
    }

    @Override
    public void setUpgrade(TurtleSide side, @Nullable UpgradeData<ITurtleUpgrade> upgrade) {
        if (!setUpgradeDirect(side, upgrade) || owner.getLevel() == null) return;
        // The fluid rates belong to the item on this side, and are lost with it, as is a feed of the burner from it.
        resetFluidRates(side);
        if (!owner.getLevel().isClientSide) burner.onUpgradeChanged(side);

        // This is a separate function to avoid updating the block when reading the NBT. We don't need to do this as
        // either the block is newly placed (and so won't have changed) or is being updated with /data, which calls
        // updateBlock for us.
        BlockEntityHelpers.updateBlock(owner);

        // Recompute peripherals in case an upgrade being removed has exposed a new peripheral.
        // TODO: Only update peripherals, or even only two sides?
        owner.updateInputsImmediately();
    }

    private boolean setUpgradeDirect(TurtleSide side, @Nullable UpgradeData<ITurtleUpgrade> upgrade) {
        var oldUpgrade = upgrades.get(side);
        if (Objects.equals(oldUpgrade == null ? null : oldUpgrade.getUpgradeData(), upgrade)) return false;
        energy.upgradeChanged(side);

        // Set new upgrade
        UpgradeHolder holder;
        if (upgrade != null) {
            upgrades.put(side, holder = new UpgradeHolder(side, upgrade));
        } else {
            upgrades.remove(side);
            holder = null;
        }

        // Create peripheral and update the computer. We *always* create a peripheral, even if the computer is not
        // active, so that getPeripheral doesn't return null.
        if (owner.getLevel() != null && !owner.getLevel().isClientSide) {
            var peripheral = holder == null ? null : (holder.peripheral = holder.getUpgrade().createPeripheral(this, side));

            var computer = owner.getServerComputer();
            if (computer != null) computer.setPeripheral(toDirection(side), peripheral);
        }

        return true;
    }

    @Override
    public @Nullable IPeripheral getPeripheral(TurtleSide side) {
        var upgrade = upgrades.get(side);
        return upgrade == null ? null : upgrade.peripheral;
    }

    private void requirePresent() {
        // This function may be called from the client (i.e. within a turtle modeller), in which case we always allow
        // it.
        var server = getLevel().getServer();
        if (server == null) return;

        if (!server.isSameThread()) throw new IllegalStateException("Must be called from the main thread");
        if (isRemoved()) throw new IllegalStateException("Turtle has been removed");
    }

    @Override
    public @Nullable UpgradeHandle<ITurtleUpgrade> getUpgradeHandle(TurtleSide side) {
        requirePresent();
        var upgrade = upgrades.get(side);
        return upgrade == null ? null : upgrade.getHandle();
    }

    @Override
    public DataComponentPatch getUpgradeData(TurtleSide side) {
        var upgrade = upgrades.get(side);
        return upgrade == null ? DataComponentPatch.EMPTY : upgrade.getData();
    }

    @Override
    public void setUpgradeData(TurtleSide side, DataComponentPatch data) {
        var upgrade = upgrades.get(side);
        if (upgrade == null || Objects.equals(upgrade.getData(), data)) return;

        upgrade.setData(data);
        // An upgrade that keeps the item it was equipped with stores its data (a device id) beside it.
        var keepsItem = upgrade.getUpgrade() instanceof AbstractTurtleUpgrade.StackAware || upgrade.getUpgrade() instanceof GenericTurtleTool;
        if (!keepsItem) upgrade.recomputeItem();

        BlockEntityHelpers.updateBlock(owner);
    }

    public Vec3 getRenderOffset(float f) {
        switch (animation) {
            case MOVE_FORWARD, MOVE_BACK, MOVE_UP, MOVE_DOWN -> {
                // Get direction
                var dir = switch (animation) {
                    case MOVE_FORWARD -> getDirection();
                    case MOVE_BACK -> getDirection().getOpposite();
                    case MOVE_UP -> Direction.UP;
                    case MOVE_DOWN -> Direction.DOWN;
                    default -> throw new IllegalStateException("Impossible direction");
                };

                var distance = -1.0 + getAnimationFraction(f);
                return new Vec3(
                    distance * dir.getStepX(),
                    distance * dir.getStepY(),
                    distance * dir.getStepZ()
                );
            }
            default -> {
                return Vec3.ZERO;
            }
        }
    }

    public float getToolRenderAngle(TurtleSide side, float f) {
        return (side == TurtleSide.LEFT && animation == TurtleAnimation.SWING_LEFT_TOOL) ||
            (side == TurtleSide.RIGHT && animation == TurtleAnimation.SWING_RIGHT_TOOL)
            ? 45.0f * (float) Math.sin(getAnimationFraction(f) * Math.PI)
            : 0.0f;
    }

    private static ComputerSide toDirection(TurtleSide side) {
        return switch (side) {
            case LEFT -> ComputerSide.LEFT;
            case RIGHT -> ComputerSide.RIGHT;
        };
    }

    /**
     * Continue the command being executed over the following ticks: the queue waits until {@code command} returns its
     * result. Only valid while a command executes; its own return value is then ignored.
     *
     * @param command The rest of the command.
     */
    public void continueOver(ActiveCommand command) {
        if (starting != null) throw new IllegalStateException("A command is already continued");
        starting = command;
    }

    /**
     * Stop the command running over several ticks, if any, without a result: the turtle is removed or unloaded.
     */
    public void abortActive() {
        var command = active;
        active = null;
        activeEntry = null;
        abortRequest = null;
        if (command != null) command.abort();
    }

    private void updateCommands() {
        if (active != null) {
            tickActive();
            return;
        }
        if (animation != TurtleAnimation.NONE && animationHoldsQueue) return;

        // If we've got a computer, ensure that we're allowed to perform work.
        var computer = owner.getServerComputer();
        if (computer != null && !computer.getMainThreadMonitor().canWork()) return;

        // Pull a new command. One queued under a kernel that closed meanwhile (its watcher may have missed it) is
        // dropped too.
        var kernel = computer == null ? null : computer.kernel();
        TurtleCommandQueueEntry nextCommand;
        synchronized (queueLock) {
            do {
                nextCommand = commandQueue.poll();
            } while (nextCommand != null && nextCommand.kernel() != null && nextCommand.kernel() != kernel);
        }
        if (nextCommand == null) return;

        // Execute the command
        var start = System.nanoTime();
        TurtleCommandResult result;
        try {
            result = nextCommand.command().execute(this);
        } catch (RuntimeException e) {
            var started = starting;
            starting = null;
            if (started != null) started.abort();

            // A genuine fault in the command (not an expected action failure): surface it to the script as a
            // thrown error via task_complete, and log it. Without the event the awaiting continuation would hang,
            // as no completion would ever fire. It is not rethrown: an exception escaping a block entity tick
            // crashes the whole server.
            LOG.error("Error running turtle command {} at {}", nextCommand.command(), getPosition(), e);
            if (computer != null) {
                computer.getMainThreadMonitor().trackWork(System.nanoTime() - start, TimeUnit.NANOSECONDS);
                computer.queueEvent(new CoreEvents.TaskComplete(nextCommand.taskId(), false, e.getMessage()));
            }
            return;
        }
        var end = System.nanoTime();
        if (computer != null) computer.getMainThreadMonitor().trackWork(end - start, TimeUnit.NANOSECONDS);

        var started = starting;
        starting = null;
        if (started != null) {
            active = started;
            activeEntry = nextCommand;
            return;
        }

        complete(computer, nextCommand, result);
    }

    private void tickActive() {
        var command = Objects.requireNonNull(active);
        var entry = Objects.requireNonNull(activeEntry);

        var computer = owner.getServerComputer();
        var kernel = computer == null ? null : computer.kernel();
        if (abortRequest == entry || (entry.kernel() != null && entry.kernel() != kernel)) {
            abortActive();
            return;
        }
        if (computer != null && !computer.getMainThreadMonitor().canWork()) return;

        var start = System.nanoTime();
        TurtleCommandResult result;
        try {
            result = command.tick();
        } catch (RuntimeException e) {
            LOG.error("Error running turtle command {} at {}", entry.command(), getPosition(), e);
            abortActive();
            if (computer != null) {
                computer.getMainThreadMonitor().trackWork(System.nanoTime() - start, TimeUnit.NANOSECONDS);
                computer.queueEvent(new CoreEvents.TaskComplete(entry.taskId(), false, e.getMessage()));
            }
            return;
        }
        if (computer != null) computer.getMainThreadMonitor().trackWork(System.nanoTime() - start, TimeUnit.NANOSECONDS);
        if (result == null) return;

        active = null;
        activeEntry = null;
        complete(computer, entry, result);
    }

    private static void complete(@Nullable ServerComputer computer, TurtleCommandQueueEntry entry, @Nullable TurtleCommandResult result) {
        // Resume the awaiting continuation through the standard task_complete event: the outcome's value, or the
        // failure as a ScriptError that TaskCompletion throws with its code (D9).
        if (computer == null) return;
        if (result == null || result.isFailure()) {
            computer.queueEvent(new CoreEvents.TaskComplete(entry.taskId(), false, toError(result)));
        } else {
            computer.queueEvent(new CoreEvents.TaskComplete(entry.taskId(), true, toOutcome(result)));
        }
    }

    /** The outcome a script gets for a command that was done or had nothing to do: its first value, else {@code true}. */
    public static Outcome<?> toOutcome(TurtleCommandResult result) {
        var values = result.getResults();
        var value = values != null && values.length > 0 ? values[0] : Boolean.TRUE;
        var reason = result.getErrorMessage();
        return result.isNothing() ? Outcome.nothing(value, reason != null ? reason : "Nothing to do") : Outcome.done(value);
    }

    /** The error a script gets for a failed command. */
    public static ScriptError toError(@Nullable TurtleCommandResult result) {
        var message = result == null ? null : result.getErrorMessage();
        var code = result == null ? null : result.getErrorCode();
        if (message == null) message = "Turtle command failed";
        return code == null ? ScriptError.of(ScriptError.Kind.STATE, message) : ScriptError.state(code, message);
    }

    private void updateAnimation() {
        if (animation != TurtleAnimation.NONE) {
            var world = getLevel();

            if (Config.turtlesCanPush) {
                // Advance entity pushing
                if (animation == TurtleAnimation.MOVE_FORWARD ||
                    animation == TurtleAnimation.MOVE_BACK ||
                    animation == TurtleAnimation.MOVE_UP ||
                    animation == TurtleAnimation.MOVE_DOWN) {
                    var pos = getPosition();
                    var moveDir = switch (animation) {
                        case MOVE_FORWARD -> getDirection();
                        case MOVE_BACK -> getDirection().getOpposite();
                        case MOVE_UP -> Direction.UP;
                        case MOVE_DOWN -> Direction.DOWN;
                        default -> throw new IllegalStateException("Impossible direction");
                    };

                    double minX = pos.getX();
                    double minY = pos.getY();
                    double minZ = pos.getZ();
                    var maxX = minX + 1.0;
                    var maxY = minY + 1.0;
                    var maxZ = minZ + 1.0;

                    var pushFrac = 1.0f - (float) (animationProgress + 1) / animationDuration;
                    var push = Math.max(pushFrac + 0.0125f, 0.0f);
                    if (moveDir.getStepX() < 0) {
                        minX += moveDir.getStepX() * push;
                    } else {
                        maxX -= moveDir.getStepX() * push;
                    }

                    if (moveDir.getStepY() < 0) {
                        minY += moveDir.getStepY() * push;
                    } else {
                        maxY -= moveDir.getStepY() * push;
                    }

                    if (moveDir.getStepZ() < 0) {
                        minZ += moveDir.getStepZ() * push;
                    } else {
                        maxZ -= moveDir.getStepZ() * push;
                    }

                    var aabb = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
                    var list = world.getEntities((Entity) null, aabb, TurtleBrain::canPush);
                    if (!list.isEmpty()) {
                        double pushStep = 1.0f / animationDuration;
                        var pushStepX = moveDir.getStepX() * pushStep;
                        var pushStepY = moveDir.getStepY() * pushStep;
                        var pushStepZ = moveDir.getStepZ() * pushStep;
                        for (var entity : list) {
                            entity.move(MoverType.PISTON, new Vec3(pushStepX, pushStepY, pushStepZ));
                        }
                    }
                }
            }

            // Advance valentines day easter egg
            if (world.isClientSide && animation == TurtleAnimation.MOVE_FORWARD && animationProgress == animationDuration / 2) {
                // Spawn love pfx if valentines day
                var currentHoliday = Holiday.getCurrent();
                if (currentHoliday == Holiday.VALENTINES) {
                    var position = getVisualPosition(1.0f);
                    var x = position.x + world.random.nextGaussian() * 0.1;
                    var y = position.y + 0.5 + world.random.nextGaussian() * 0.1;
                    var z = position.z + world.random.nextGaussian() * 0.1;
                    world.addParticle(
                        ParticleTypes.HEART, x, y, z,
                        world.random.nextGaussian() * 0.02,
                        world.random.nextGaussian() * 0.02,
                        world.random.nextGaussian() * 0.02
                    );
                }
            }

            // Wait for anim completion
            lastAnimationProgress = animationProgress;
            if (++animationProgress >= animationDuration) {
                animation = TurtleAnimation.NONE;
                animationProgress = 0;
                lastAnimationProgress = 0;
            }
        }
    }

    private static boolean canPush(Entity entity) {
        return !entity.isSpectator() && entity.getPistonPushReaction() != PushReaction.IGNORE;
    }

    private float getAnimationFraction(float f) {
        var next = (float) animationProgress / animationDuration;
        var previous = (float) lastAnimationProgress / animationDuration;
        return previous + (next - previous) * f;
    }

    @Override
    public ItemStack getItemSnapshot(int slot) {
        return owner.getItemSnapshot(slot);
    }

    private final class UpgradeHolder extends AbstractUpgradeHolder<ITurtleUpgrade> {
        private final TurtleSide side;
        private @Nullable IPeripheral peripheral;

        private UpgradeHolder(TurtleSide side, UpgradeData<ITurtleUpgrade> upgrade) {
            super(upgrade);
            this.side = side;
        }

        @Override
        protected void requireValid() {
            if (upgrades.get(side) != this) throw new IllegalStateException("Upgrade is no longer present");
            requirePresent();
        }

        @Override
        protected void setChanged() {
            if (quietUpgradeChange) {
                owner.onTileEntityChange();
                upgradeSyncPending = true;
            } else {
                energy.itemChanged(side);
                BlockEntityHelpers.updateBlock(owner);
            }
        }

        @Override
        protected void remove() {
            setUpgrade(side, null);
        }
    }
}
