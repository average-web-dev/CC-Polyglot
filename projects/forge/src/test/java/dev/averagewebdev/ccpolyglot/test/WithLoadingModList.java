// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.test;

import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.Map;

/**
 * Installs an empty {@link LoadingModList} before Minecraft is bootstrapped outside FML.
 * <p>
 * NeoForge's {@code FeatureFlags} reads the loading mod list in its static initialiser, which fails without one. Put
 * this before {@code @WithMinecraft}: extensions run in declaration order.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(WithLoadingModList.Setup.class)
public @interface WithLoadingModList {
    class Setup implements BeforeAllCallback {
        @Override
        public void beforeAll(ExtensionContext context) {
            if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
    }
}
