// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.asm;

import dev.averagewebdev.ccrhino.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import dev.averagewebdev.ccrhino.core.methods.MethodSupplier;
import dev.averagewebdev.ccrhino.core.methods.PeripheralMethod;

import java.util.List;

/**
 * Replaces {@link PeripheralMethodSupplier} with a version which lifts {@link ApiMethod}s to {@link PeripheralMethod}.
 * As none of our peripherals need {@link IComputerAccess}, this is entirely safe.
 */
public final class TPeripheralMethodSupplier implements MethodSupplier<PeripheralMethod> {
    static final TPeripheralMethodSupplier INSTANCE = new TPeripheralMethodSupplier();

    private TPeripheralMethodSupplier() {
    }

    @Override
    public boolean forEachSelfMethod(Object object, UntargetedConsumer<PeripheralMethod> consumer) {
        return TApiMethodSupplier.INSTANCE.forEachSelfMethod(object, (name, method, info) -> consumer.accept(name, cast(method), null));
    }

    @Override
    public boolean forEachMethod(Object object, TargetedConsumer<PeripheralMethod> consumer) {
        return TApiMethodSupplier.INSTANCE.forEachMethod(object, (target, name, method, info) -> consumer.accept(target, name, cast(method), null));
    }

    private static PeripheralMethod cast(ApiMethod method) {
        return (target, context, computer, args) -> method.apply(target, context, args);
    }

    public static MethodSupplier<PeripheralMethod> create(List<GenericMethod> genericMethods) {
        return INSTANCE;
    }
}
