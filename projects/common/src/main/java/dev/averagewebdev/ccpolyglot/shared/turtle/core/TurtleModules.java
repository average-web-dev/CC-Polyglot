// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeHandle;
import dev.averagewebdev.ccpolyglot.impl.AbstractUpgradeHolder;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerComputer;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ServerContext;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModule;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleUpgrade;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Objects;

/**
 * A turtle's module slots (#97): items the turtle plugs in itself, each a device of the turtle on none of its sides
 * (a modem, a shulker box, a battery). As many as the attribute {@code module_slots} says; a module in a slot the turtle
 * no longer has (its base lowered in the config) stays there without a device until it is taken out.
 */
public final class TurtleModules {
    /** The most module slots a turtle can have (the attribute's maximum). */
    public static final int MAX_SLOTS = 32;

    private final TurtleBrain brain;
    private final @Nullable Module[] modules = new Module[MAX_SLOTS];

    TurtleModules(TurtleBrain brain) {
        this.brain = brain;
    }

    /**
     * The module of an item: the module upgrade that names it, or else, for any item that holds items, fluids or
     * energy, the equipment module (a tool with contents too, which acts only as its store there).
     *
     * @param registries The registries.
     * @param stack      The item, of any count (a module takes one).
     * @return The module, or {@code null} if the item is none.
     */
    public static @Nullable UpgradeData<ITurtleUpgrade> moduleOf(HolderLookup.Provider registries, ItemStack stack) {
        var module = TurtleUpgrades.instance().get(registries, stack, x -> x instanceof TurtleModuleUpgrade);
        if (module != null || stack.isEmpty()) return module;

        var item = stack.copyWithCount(1);
        return registries.lookupOrThrow(ITurtleUpgrade.REGISTRY).listElements()
            .filter(x -> x.value() instanceof TurtleEquipment equipment && equipment.isUpgradeItem(item) && equipment.isModuleItem(item))
            .findFirst()
            .map(x -> UpgradeData.of(x, item, x.value().getUpgradeData(item)))
            .orElse(null);
    }

    /**
     * Whether a module is worn on the turtle's back (#97 P6): equipment that holds items, a shulker box or a backpack.
     *
     * @param module The module.
     * @return Whether it may be worn on the back.
     */
    public static boolean isBackModule(UpgradeData<ITurtleUpgrade> module) {
        if (!(module.upgrade() instanceof TurtleEquipment)) return false;
        var item = PlatformHelper.ItemReference.readOnly(module.getUpgradeItem().copyWithCount(1));
        return PlatformHelper.get().getContainer(item) != null;
    }

    /**
     * The slot of the module worn on the back: the first that {@linkplain #isBackModule may be worn there}.
     *
     * @param contents The modules.
     * @return The slot, or {@code -1} for none.
     */
    public static int backSlot(TurtleModuleContents contents) {
        return contents.modules().stream()
            .filter(x -> isBackModule(x.module()))
            .mapToInt(TurtleModuleContents.Entry::slot)
            .min().orElse(-1);
    }

    /**
     * The slot of the module worn on the back, among the slots the turtle has.
     *
     * @return The slot, or {@code -1} for none.
     */
    public int backSlot() {
        var size = size();
        for (var slot = 0; slot < size; slot++) {
            var module = modules[slot];
            if (module != null && isBackModule(module.getUpgradeData())) return slot;
        }
        return -1;
    }

    /** The module slots the turtle has now. */
    public int size() {
        return Math.min(MAX_SLOTS, brain.getAttributes().getInt(ModRegistry.CarrierAttributes.MODULE_SLOTS.get()));
    }

    /**
     * The module in a slot.
     *
     * @param slot The slot.
     * @return The module, or {@code null} for an empty slot (or one out of range).
     */
    public @Nullable TurtleModule get(int slot) {
        return slot >= 0 && slot < MAX_SLOTS ? modules[slot] : null;
    }

    /**
     * The module whose device has this id.
     *
     * @param deviceId The device's id.
     * @return The module, or {@code null}.
     */
    public @Nullable TurtleModule find(String deviceId) {
        for (var module : modules) {
            if (module != null && deviceId.equals(module.deviceId)) return module;
        }
        return null;
    }

    /**
     * The highest filled slot plus one: the slots a lower {@link #size()} would leave filled.
     *
     * @return The number of slots in use.
     */
    public int usedSlots() {
        for (var slot = MAX_SLOTS; slot > 0; slot--) {
            if (modules[slot - 1] != null) return slot;
        }
        return 0;
    }

    /**
     * Put a module into a slot, or empty it.
     *
     * @param slot   The slot.
     * @param module The module, or {@code null}.
     * @return Whether it was put there: an empty slot may be emptied anywhere, a module goes only into a slot the
     * turtle has.
     */
    public boolean set(int slot, @Nullable UpgradeData<ITurtleUpgrade> module) {
        if (slot < 0 || slot >= MAX_SLOTS || (module != null && slot >= size())) return false;
        setDirect(slot, module);
        brain.modulesChanged(slot);
        return true;
    }

    private void setDirect(int slot, @Nullable UpgradeData<ITurtleUpgrade> module) {
        var old = modules[slot];
        if (old != null) {
            unplug(old);
            modules[slot] = null;
        }
        if (module != null) {
            var created = modules[slot] = new Module(slot, module);
            if (plug(created)) attach(created);
        }
    }

    /**
     * The modules, as the turtle and its item keep them.
     *
     * @return The contents.
     */
    public TurtleModuleContents contents() {
        var entries = new ArrayList<TurtleModuleContents.Entry>();
        for (var module : modules) {
            if (module != null) entries.add(new TurtleModuleContents.Entry(module.slot, module.getUpgradeData()));
        }
        return new TurtleModuleContents(entries);
    }

    /**
     * Replace the modules, when the turtle is loaded, placed or synced.
     *
     * @param contents The modules.
     */
    public void load(TurtleModuleContents contents) {
        var loaded = new @Nullable UpgradeData<?>[MAX_SLOTS];
        for (var entry : contents.modules()) loaded[entry.slot()] = entry.module();

        for (var slot = 0; slot < MAX_SLOTS; slot++) {
            @SuppressWarnings("unchecked")
            var module = (@Nullable UpgradeData<ITurtleUpgrade>) loaded[slot];
            var old = modules[slot];
            if (old == null ? module == null : module != null && old.getUpgradeData().equals(module)) continue;
            setDirect(slot, module);
            brain.moduleSwapped(slot);
        }
    }

    /**
     * Plug in what is not yet (a turtle loaded before it was in a level) and the modules in slots the turtle has again;
     * unplug those in slots it lost. Called every tick and when the turtle's attributes change.
     */
    void refresh() {
        var size = size();
        for (var module : modules) {
            if (module == null) continue;
            if (module.slot >= size) {
                if (module.plugged) unplug(module);
            } else if (plug(module)) {
                attach(module);
            }
        }
    }

    /**
     * Attach every module's device to a new computer of the turtle.
     *
     * @param computer The computer.
     */
    void attach(ServerComputer computer) {
        for (var module : modules) {
            if (module == null) continue;
            plug(module);
            if (module.device != null) attach(computer, module);
        }
    }

    /** Called every tick, on the client and the server. */
    void tick() {
        var level = brain.getOwner().getLevel();
        if (level != null && !level.isClientSide) refresh();

        var size = size();
        for (var module : modules) {
            if (module != null && module.slot < size && module.getUpgrade() instanceof TurtleModuleUpgrade upgrade) {
                upgrade.update(module);
            }
        }
    }

    /** Create a module's device if it has none yet; whether it was created now. */
    private boolean plug(Module module) {
        if (module.plugged) return false;
        var level = brain.getOwner().getLevel();
        if (level == null || level.isClientSide || module.slot >= size()) return false;

        module.plugged = true;
        module.device = module.getUpgrade() instanceof TurtleModuleUpgrade upgrade ? upgrade.createDevice(module) : null;
        return true;
    }

    private void attach(Module module) {
        var computer = brain.getOwner().getServerComputer();
        if (computer != null && module.device != null) attach(computer, module);
    }

    private void attach(ServerComputer computer, Module module) {
        var device = Objects.requireNonNull(module.device);
        var server = Objects.requireNonNull(brain.getOwner().getLevel().getServer());
        var id = ServerContext.get(server).deviceIds().upgradeId(module.getData(), device, module::updateData);
        if (module.deviceId != null && !module.deviceId.equals(id)) computer.setDevice(module.deviceId, null);
        module.deviceId = id;
        computer.setDevice(id, device);
    }

    private void unplug(Module module) {
        var computer = brain.getOwner().getServerComputer();
        if (computer != null && module.deviceId != null) computer.setDevice(module.deviceId, null);
        module.deviceId = null;
        module.device = null;
        module.plugged = false;
    }

    private final class Module extends AbstractUpgradeHolder<ITurtleUpgrade> implements TurtleModule {
        private final int slot;
        private boolean plugged;
        private @Nullable IPeripheral device;
        private @Nullable String deviceId;

        private Module(int slot, UpgradeData<ITurtleUpgrade> module) {
            super(module);
            this.slot = slot;
        }

        @Override
        public TurtleAccessInternal turtle() {
            return brain;
        }

        @Override
        public int slot() {
            return slot;
        }

        @Override
        public ITurtleUpgrade upgrade() {
            return getUpgrade();
        }

        @Override
        public ItemStack item() {
            return getItem();
        }

        @Override
        public DataComponentPatch data() {
            return getData();
        }

        @Override
        public void updateData(DataComponentPatch data) {
            if (Objects.equals(getData(), data)) return;
            setData(data);
            // An upgrade that keeps the item it was plugged in with stores its data (a device id) beside it.
            if (!(getUpgrade() instanceof AbstractTurtleUpgrade.StackAware)) recomputeItem();
            brain.moduleSwapped(slot);
        }

        @Override
        public UpgradeHandle<ITurtleUpgrade> handle() {
            return getHandle();
        }

        @Override
        public @Nullable IPeripheral device() {
            return device;
        }

        @Override
        public @Nullable String deviceId() {
            return deviceId;
        }

        @Override
        protected void requireValid() {
            if (modules[slot] != this) throw new IllegalStateException("Module is no longer present");
            brain.requirePresent();
        }

        @Override
        protected void setChanged() {
            brain.moduleItemChanged(slot);
        }

        @Override
        protected void remove() {
            set(slot, null);
        }
    }
}
