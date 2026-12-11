// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package cc.tweaked.web;

import cc.tweaked.web.js.Callbacks;
import dev.averagewebdev.ccpolyglot.api.filesystem.Mount;
import dev.averagewebdev.ccpolyglot.core.computer.GlobalEnvironment;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * The {@link GlobalEnvironment} for all {@linkplain EmulatedComputer emulated computers}. This reads resources and
 * version information from {@linkplain Callbacks the resources module}.
 */
final class EmulatorEnvironment implements GlobalEnvironment {
    public static final EmulatorEnvironment INSTANCE = new EmulatorEnvironment();

    private final String version = Callbacks.getModVersion();
    private @Nullable ResourceMount romMount;
    private byte @Nullable [] bios;

    private EmulatorEnvironment() {
    }

    @Override
    public String getHostString() {
        return "ComputerCraft " + version + " (tweaked.cc)";
    }

    @Override
    public String getUserAgent() {
        return "cc_polyglot/" + version;
    }

    @Override
    public Mount createResourceMount(String domain, String subPath) {
        if (domain.equals("cc_polyglot") && subPath.equals("lua/rom")) {
            return romMount != null ? romMount : (romMount = new ResourceMount());
        } else {
            throw new IllegalArgumentException("Unknown domain or subpath");
        }
    }

    @Override
    public InputStream createResourceFile(String domain, String subPath) {
        if (domain.equals("cc_polyglot") && subPath.equals("lua/bios.lua")) {
            var biosContents = bios != null ? bios : (bios = Callbacks.getResource("bios.lua"));
            return new ByteArrayInputStream(biosContents);
        } else {
            throw new IllegalArgumentException("Unknown domain or subpath");
        }
    }
}
