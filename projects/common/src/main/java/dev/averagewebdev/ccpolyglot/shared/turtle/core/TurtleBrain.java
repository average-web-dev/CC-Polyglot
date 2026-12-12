// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import com.mojang.authlib.GameProfile;
<<<<<<< HEAD
=======
import com.mojang.serialization.Codec;
import dev.averagewebdev.ccpolyglot.api.lua.ILuaCallback;
import dev.averagewebdev.ccpolyglot.api.lua.MethodResult;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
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
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.container.InventoryDelegate;
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.GenericTurtleTool;
import dev.averagewebdev.ccpolyglot.shared.util.BlockEntityHelpers;
import dev.averagewebdev.ccpolyglot.shared.util.DirectionUtil;
import dev.averagewebdev.ccpolyglot.shared.util.Holiday;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.particles.ParticleTypes;
<<<<<<< HEAD
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
=======
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Objects;
import java.util.Queue;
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

    private static final Codec<GameProfile> GAME_PROFILE_CODEC = ExtraCodecs.STORED_GAME_PROFILE.codec();

    private static final int ANIM_DURATION = 8;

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
    private int fuelLevel = 0;
    // Per-(turtle-relative-)side Forge Energy I/O rates in FE/t; 0 disables that direction on that side.
    // Charging is unlimited by default (turtles accept energy out of the box), discharging is off.
    private final int[] chargeRate = newRates(Config.turtleDefaultChargeRate);
    private final int[] dischargeRate = newRates(Config.turtleDefaultDischargeRate);
    // Per equipped tank (left, right) and turtle-relative side: the mB/t neighbours may put in / take out.
    private final int[] fluidFillRate = newFluidRates(Config.turtleDefaultFluidFillRate);
    private final int[] fluidDrainRate = newFluidRates(Config.turtleDefaultFluidDrainRate);
    private int colourHex = -1;
    private @Nullable Identifier overlay = null;

    private TurtleAnimation animation = TurtleAnimation.NONE;
    private int animationProgress = 0;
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

    public ComputerFamily getFamily() {
        return owner.getFamily();
    }

    public void setupComputer(ServerComputer computer) {
        for (var side : TurtleSide.values()) {
            computer.setPeripheral(toDirection(side), getPeripheral(side));
        }
    }

    public void update() {
        var world = getLevel();
        if (!world.isClientSide()) {
            // Advance movement
            updateCommands();

            // The block may have been broken while the command was executing (for instance, if a block explodes
            // when being mined). If so, abort.
            if (owner.isRemoved()) return;

            // Actively push energy out of any side with a discharge rate (FE doesn't flow on its own).
            pushEnergy(world);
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
     * @param nbt The tag to read from
     */
    private void readCommon(ValueInput nbt) {
        // Read fields
<<<<<<< HEAD
        colourHex = nbt.contains(NBT_COLOUR) ? nbt.getInt(NBT_COLOUR) : -1;
        fuelLevel = nbt.contains(NBT_FUEL) ? nbt.getInt(NBT_FUEL) : 0;
        readRates(nbt, NBT_CHARGE_RATES, chargeRate, Config.turtleDefaultChargeRate);
        readRates(nbt, NBT_DISCHARGE_RATES, dischargeRate, Config.turtleDefaultDischargeRate);
        readRates(nbt, NBT_FLUID_FILL_RATES, fluidFillRate, Config.turtleDefaultFluidFillRate);
        readRates(nbt, NBT_FLUID_DRAIN_RATES, fluidDrainRate, Config.turtleDefaultFluidDrainRate);
        overlay = nbt.contains(NBT_OVERLAY) ? NBTUtil.decodeFrom(TurtleOverlay.CODEC, registries, nbt, NBT_OVERLAY) : null;
=======
        colourHex = nbt.getIntOr(NBT_COLOUR, -1);
        fuelLevel = nbt.getIntOr(NBT_FUEL, 0);
        overlay = nbt.read(NBT_OVERLAY, Identifier.CODEC).orElse(null);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        // Read upgrades
        setUpgradeDirect(TurtleSide.LEFT, nbt.read(NBT_LEFT_UPGRADE, TurtleUpgrades.instance().upgradeDataCodec()).orElse(null));
        setUpgradeDirect(TurtleSide.RIGHT, nbt.read(NBT_RIGHT_UPGRADE, TurtleUpgrades.instance().upgradeDataCodec()).orElse(null));
    }

    private void writeCommon(ValueOutput nbt) {
        nbt.putInt(NBT_FUEL, fuelLevel);
        nbt.putIntArray(NBT_CHARGE_RATES, chargeRate.clone());
        nbt.putIntArray(NBT_DISCHARGE_RATES, dischargeRate.clone());
        nbt.putIntArray(NBT_FLUID_FILL_RATES, fluidFillRate.clone());
        nbt.putIntArray(NBT_FLUID_DRAIN_RATES, fluidDrainRate.clone());
        if (colourHex != -1) nbt.putInt(NBT_COLOUR, colourHex);
        nbt.storeNullable(NBT_OVERLAY, Identifier.CODEC, overlay);

        // Write upgrades
        nbt.storeNullable(NBT_LEFT_UPGRADE, TurtleUpgrades.instance().upgradeDataCodec(), getUpgradeWithData(TurtleSide.LEFT));
        nbt.storeNullable(NBT_RIGHT_UPGRADE, TurtleUpgrades.instance().upgradeDataCodec(), getUpgradeWithData(TurtleSide.RIGHT));
    }

    public void readFromNBT(ValueInput nbt) {
        readCommon(nbt);

        // Read state
        selectedSlot = nbt.getIntOr(NBT_SLOT, 0);

        // Read owner
        owningPlayer = nbt.read("Owner", GAME_PROFILE_CODEC).orElse(null);
    }

    public void writeToNBT(ValueOutput nbt) {
        writeCommon(nbt);

        // Write state
        nbt.putInt(NBT_SLOT, selectedSlot);
        nbt.storeNullable("Owner", GAME_PROFILE_CODEC, owningPlayer);
    }

    public void readDescription(ValueInput nbt) {
        readCommon(nbt);

        // Animation
        var anim = TurtleAnimation.values()[nbt.getIntOr("Animation", 0)];
        if (anim != animation &&
            anim != TurtleAnimation.WAIT &&
            anim != TurtleAnimation.SHORT_WAIT &&
            anim != TurtleAnimation.NONE) {
            animation = anim;
            animationProgress = 0;
            lastAnimationProgress = 0;
        }
    }

    public void writeDescription(ValueOutput nbt) {
        writeCommon(nbt);
        nbt.putInt("Animation", animation.ordinal());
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
        if (world.isClientSide() || getLevel().isClientSide()) {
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
        if (getLevel().isClientSide()) throw new UnsupportedOperationException("Cannot set the slot on the client");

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
        return Math.min(fuelLevel, getEnergyCapacity());
    }

    @Override
    public void setEnergyLevel(int level) {
        fuelLevel = Math.min(level, getEnergyCapacity());
        owner.onTileEntityChange();
    }

    @Override
    public int getEnergyCapacity() {
        return owner.getEnergyCapacity();
    }

    @Override
<<<<<<< HEAD
    public boolean consumeEnergy(int fuel) {
        if (getLevel().isClientSide) throw new UnsupportedOperationException("Cannot consume fuel on the client");
=======
    public boolean consumeFuel(int fuel) {
        if (getLevel().isClientSide()) throw new UnsupportedOperationException("Cannot consume fuel on the client");
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        var consumption = Math.max(fuel, 0);
        if (getEnergyLevel() >= consumption) {
            setEnergyLevel(getEnergyLevel() - consumption);
            return true;
        }
        return false;
    }

    @Override
<<<<<<< HEAD
    public void addEnergy(int fuel) {
        if (getLevel().isClientSide) throw new UnsupportedOperationException("Cannot add fuel on the client");
=======
    public void addFuel(int fuel) {
        if (getLevel().isClientSide()) throw new UnsupportedOperationException("Cannot add fuel on the client");
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        var addition = Math.max(fuel, 0);
        setEnergyLevel(getEnergyLevel() + addition);
    }

    @Override
<<<<<<< HEAD
    public int getChargeRate(ComputerSide side) {
        return chargeRate[side.ordinal()];
    }
=======
    public MethodResult executeCommand(TurtleCommand command) {
        if (getLevel().isClientSide()) throw new UnsupportedOperationException("Cannot run commands on the client");
        if (commandQueue.size() > 16) return MethodResult.of(false, "Too many ongoing turtle commands");
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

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
            var rate = Math.min(dischargeRate[side.ordinal()], Config.turtleMaxDischargeRate);
            var available = Math.min(rate, getEnergyLevel());
            if (available <= 0) continue;
            var dir = DirectionUtil.toWorld(facing, side);
            var handle = PlatformHelper.get().getEnergyStorage(world, pos.relative(dir), dir.getOpposite());
            if (handle == null) continue;
            var moved = handle.receiveEnergy(available, false);
            if (moved > 0) consumeEnergy(Math.min(moved, available));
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
        if (getLevel().isClientSide()) throw new UnsupportedOperationException("Cannot play animations on the client");

        this.animation = animation;
        animationHoldsQueue = true;
        if (this.animation == TurtleAnimation.SHORT_WAIT) {
            animationProgress = ANIM_DURATION / 2;
            lastAnimationProgress = ANIM_DURATION / 2;
        } else {
            animationProgress = 0;
            lastAnimationProgress = 0;
        }
        BlockEntityHelpers.updateBlock(owner);
    }

<<<<<<< HEAD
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
=======
    public @Nullable Identifier getOverlay() {
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        return overlay;
    }

    public void setOverlay(@Nullable Identifier overlay) {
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
        // The fluid rates belong to the item on this side, and are lost with it.
        resetFluidRates(side);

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

        // Set new upgrade
        UpgradeHolder holder;
        if (upgrade != null) {
            upgrades.put(side, holder = new UpgradeHolder(side, upgrade));
        } else {
            upgrades.remove(side);
            holder = null;
        }

<<<<<<< HEAD
        // Create peripheral and update the computer. We *always* create a peripheral, even if the computer is not
        // active, so that getPeripheral doesn't return null.
        if (owner.getLevel() != null && !owner.getLevel().isClientSide) {
            var peripheral = holder == null ? null : (holder.peripheral = holder.getUpgrade().createPeripheral(this, side));

            var computer = owner.getServerComputer();
            if (computer != null) computer.setPeripheral(toDirection(side), peripheral);
=======
        // Create peripherals
        if (owner.getLevel() != null && !owner.getLevel().isClientSide()) {
            updatePeripherals(owner.createServerComputer());
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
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

                    var pushFrac = 1.0f - (float) (animationProgress + 1) / ANIM_DURATION;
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
                        double pushStep = 1.0f / ANIM_DURATION;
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
            if (world.isClientSide() && animation == TurtleAnimation.MOVE_FORWARD && animationProgress == 4) {
                // Spawn love pfx if valentines day
                var currentHoliday = Holiday.getCurrent();
                if (currentHoliday == Holiday.VALENTINES) {
                    var position = getVisualPosition(1.0f);
<<<<<<< HEAD
                    var x = position.x + world.random.nextGaussian() * 0.1;
                    var y = position.y + 0.5 + world.random.nextGaussian() * 0.1;
                    var z = position.z + world.random.nextGaussian() * 0.1;
                    world.addParticle(
                        ParticleTypes.HEART, x, y, z,
                        world.random.nextGaussian() * 0.02,
                        world.random.nextGaussian() * 0.02,
                        world.random.nextGaussian() * 0.02
                    );
=======
                    if (position != null) {
                        var x = position.x + world.getRandom().nextGaussian() * 0.1;
                        var y = position.y + 0.5 + world.getRandom().nextGaussian() * 0.1;
                        var z = position.z + world.getRandom().nextGaussian() * 0.1;
                        world.addParticle(
                            ParticleTypes.HEART, x, y, z,
                            world.getRandom().nextGaussian() * 0.02,
                            world.getRandom().nextGaussian() * 0.02,
                            world.getRandom().nextGaussian() * 0.02
                        );
                    }
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
                }
            }

            // Wait for anim completion
            lastAnimationProgress = animationProgress;
            if (++animationProgress >= ANIM_DURATION) {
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
        var next = (float) animationProgress / ANIM_DURATION;
        var previous = (float) lastAnimationProgress / ANIM_DURATION;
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
<<<<<<< HEAD
        protected void requireValid() {
            if (upgrades.get(side) != this) throw new IllegalStateException("Upgrade is no longer present");
            requirePresent();
        }

        @Override
        protected void setChanged() {
            BlockEntityHelpers.updateBlock(owner);
        }
=======
        public MethodResult resume(Object[] response) {
            if (response.length < 3 || !(response[1] instanceof Number id) || !(response[2] instanceof Boolean)) {
                return pull;
            }

            if (id.intValue() != command) return pull;

            return MethodResult.of(Arrays.copyOfRange(response, 2, response.length));
        }
    }

    private static final class UpgradeInstance {
        private Holder.@Nullable Reference<ITurtleUpgrade> upgrade;
        private DataComponentPatch data = DataComponentPatch.EMPTY;
        private @Nullable IPeripheral peripheral;

        private @Nullable UpgradeData<ITurtleUpgrade> cachedUpgradeData;

        private void setUpgrade(@Nullable UpgradeData<ITurtleUpgrade> upgrade) {
            if (upgrade == null) {
                this.upgrade = null;
                data = DataComponentPatch.EMPTY;
                cachedUpgradeData = null;
            } else {
                this.upgrade = upgrade.holder();
                this.data = upgrade.data();
                this.cachedUpgradeData = upgrade;
            }
        }

        private @Nullable UpgradeData<ITurtleUpgrade> getUpgrade() {
            if (upgrade == null) return null;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

        @Override
        protected void remove() {
            setUpgrade(side, null);
        }
    }
}
