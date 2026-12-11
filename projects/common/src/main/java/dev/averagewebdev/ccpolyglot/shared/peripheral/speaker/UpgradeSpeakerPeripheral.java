// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.speaker;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.shared.network.client.SpeakerStopClientMessage;
import dev.averagewebdev.ccpolyglot.shared.network.server.ServerNetworking;


/**
 * A speaker peripheral which is used on an upgrade, and so is only attached to one computer.
 */
public abstract class UpgradeSpeakerPeripheral extends SpeakerPeripheral {
    public static final String ADJECTIVE = "upgrade.cc_polyglot.speaker.adjective";

    @Override
    public void detach(IComputerAccess computer) {
        super.detach(computer);

        // We could be in the process of shutting down the server, so we can't send packets in this case.
        var server = getLevel().getServer();
        if (server.isStopped()) return;

        ServerNetworking.sendToAllPlayers(new SpeakerStopClientMessage(getSource()), server);
    }
}
