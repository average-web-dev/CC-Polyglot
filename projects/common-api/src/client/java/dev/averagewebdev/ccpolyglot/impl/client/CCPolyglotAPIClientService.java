// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl.client;

import com.mojang.serialization.Codec;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModel;
import dev.averagewebdev.ccpolyglot.impl.Services;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * Bridge between implementation
 * <p>
 * Do <strong>NOT</strong> directly reference this class. It exists for internal use by the API.
 */
@ApiStatus.Internal
public interface CCPolyglotAPIClientService {
    static CCPolyglotAPIClientService get() {
        var instance = Instance.INSTANCE;
        return instance == null ? Services.raise(CCPolyglotAPIClientService.class, Instance.ERROR) : instance;
    }

    Codec<TurtleUpgradeModel.Unbaked> getTurtleUpgradeModelCodec();

    final class Instance {
        static final @Nullable CCPolyglotAPIClientService INSTANCE;
        static final @Nullable Throwable ERROR;

        static {
            var helper = Services.tryLoad(CCPolyglotAPIClientService.class);
            INSTANCE = helper.instance();
            ERROR = helper.error();
        }

        private Instance() {
        }
    }
}
