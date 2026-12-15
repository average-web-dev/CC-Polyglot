// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration.jade;

import dev.averagewebdev.ccpolyglot.shared.computer.blocks.AbstractComputerBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.diskdrive.DiskDriveBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.diskdrive.DiskDriveBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlock;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Our plugin for <a href="https://modrinth.com/mod/jade">Jade</a>: what the tooltip shows for computers, turtles and
 * disk drives.
 * <p>
 * Jade finds it through {@link WailaPlugin} on NeoForge and the {@code jade} entrypoint on Fabric, so nothing here is
 * loaded without Jade. Each provider is a switch in Jade's config (its uid, translated as
 * {@code config.jade.plugin_cc_polyglot.<path>}).
 */
@WailaPlugin
public final class JadeCCPolyglot implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(DiskDriveProvider.INSTANCE, DiskDriveBlockEntity.class);
        registration.registerBlockDataProvider(TurtleUpgradesProvider.INSTANCE, TurtleBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(ComputerProvider.INSTANCE, AbstractComputerBlock.class);
        registration.registerBlockComponent(TurtleUpgradesProvider.INSTANCE, TurtleBlock.class);
        registration.registerBlockComponent(DiskDriveProvider.INSTANCE, DiskDriveBlock.class);
    }
}
