// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IDynamicPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.core.computer.GuardedContext;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Set;

public final class GenericPeripheral implements IDynamicPeripheral {
    private final BlockEntity tile;
    private final Direction side;

    private final String type;
    private final Set<String> additionalTypes;
    private final List<SaturatedMethod> methods;

    private @Nullable GuardedContext contextWrapper;
    private final GuardedContext.Guard guard;

    GenericPeripheral(BlockEntity tile, Direction side, String type, Set<String> additionalTypes, List<SaturatedMethod> methods) {
        this.side = side;
        this.tile = tile;
        this.type = type;
        this.additionalTypes = additionalTypes;
        this.methods = methods;
        this.guard = () -> !tile.isRemoved() && tile.getLevel() != null && tile.getLevel().isLoaded(tile.getBlockPos());
    }

    public Direction side() {
        return side;
    }

    @Override
    public String[] getMethodNames() {
        var names = new String[methods.size()];
        for (var i = 0; i < methods.size(); i++) names[i] = methods.get(i).getName();
        return names;
    }

    @Override
    public MethodResult callMethod(IComputerAccess computer, IContext context, int method, IArguments arguments) throws ScriptException {
        var contextWrapper = this.contextWrapper;
        if (contextWrapper == null || !contextWrapper.wraps(context)) {
            contextWrapper = this.contextWrapper = new GuardedContext(context, guard);
        }

        return methods.get(method).apply(contextWrapper, computer, arguments);
    }

    @Override
    public String getType() {
        return type;
    }

    @Override
    public Set<String> getAdditionalTypes() {
        return additionalTypes;
    }

    @Override
    public Object getTarget() {
        return tile;
    }

    @Override
    public boolean equals(@Nullable IPeripheral other) {
        if (other == this) return true;
        if (!(other instanceof GenericPeripheral generic)) return false;

        return tile == generic.tile && methods.equals(generic.methods);
    }
}
