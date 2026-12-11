// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.computer.core;

import dev.averagewebdev.ccpolyglot.api.component.ComputerComponent;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerSystem;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPIFactory;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.core.apis.ComputerAccess;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.computer.ApiLifecycle;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * Implementation of {@link IComputerSystem} for usage by externally registered APIs.
 *
 * @see IComputerAPIFactory
 */
final class ComputerSystem extends ComputerAccess implements IComputerSystem, ApiLifecycle {
    private final ServerComputer computer;
    private final IAPIEnvironment environment;
    private final Map<ComputerComponent<?>, Object> components;

    private boolean active;

    ComputerSystem(ServerComputer computer, IAPIEnvironment environment, Map<ComputerComponent<?>, Object> components) {
        super(environment);
        this.computer = computer;
        this.environment = environment;
        this.components = components;
    }

    void activate() {
        active = true;
    }

    @Override
    public void shutdown() {
        unmountAll();
    }

    @Override
    public String getAttachmentName() {
        return "computer";
    }

    @Override
    public ServerLevel getLevel() {
        if (!active) {
            throw new IllegalStateException("""
                Cannot access level when constructing the API. Computers are not guaranteed to stay in one place and
                APIs should not rely on the level remaining constant. Instead, call this method when needed.
                """.replace('\n', ' ').strip()
            );
        }
        return computer.getLevel();
    }

    @Override
    public BlockPos getPosition() {
        if (!active) {
            throw new IllegalStateException("""
                Cannot access computer position when constructing the API. Computers are not guaranteed to stay in one
                place and APIs should not rely on the position remaining constant. Instead, call this method when
                needed.
                """.replace('\n', ' ').strip()
            );
        }
        return computer.getPosition();
    }

    @Nullable
    @Override
    public String getLabel() {
        return environment.getLabel();
    }

    @Override
    public Map<String, IPeripheral> getAvailablePeripherals() {
        // TODO: Should this return peripherals on the current computer?
        return Map.of();
    }

    @Nullable
    @Override
    public IPeripheral getAvailablePeripheral(String name) {
        return null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> @Nullable T getComponent(ComputerComponent<T> component) {
        return (T) components.get(component);
    }
}
