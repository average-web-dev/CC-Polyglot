// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.network.server;

import dev.averagewebdev.ccpolyglot.shared.computer.menu.ComputerMenu;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessages;
import dev.averagewebdev.ccpolyglot.shared.network.codec.MoreStreamCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * Turn on, shutdown, or reboot the currently open computer.
 */
public final class ComputerActionServerMessage extends ComputerServerMessage {
    public static final StreamCodec<RegistryFriendlyByteBuf, ComputerActionServerMessage> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, ComputerActionServerMessage::containerId,
        MoreStreamCodecs.ofEnum(Action.class), x -> x.action,
        ComputerActionServerMessage::new
    );

    private final Action action;

    public ComputerActionServerMessage(AbstractContainerMenu menu, Action action) {
        this(menu.containerId, action);
    }

    private ComputerActionServerMessage(int menu, Action action) {
        super(menu);
        this.action = action;
    }

    @Override
    protected void handle(ServerNetworkContext context, ComputerMenu container) {
        switch (action) {
            case TERMINATE -> container.getComputer().terminate();
            case TURN_ON -> container.getComputer().turnOn();
            case REBOOT -> container.getComputer().reboot();
            case SHUTDOWN -> container.getComputer().shutdown();
        }
    }

    @Override
    public CustomPacketPayload.Type<ComputerActionServerMessage> type() {
        return NetworkMessages.COMPUTER_ACTION;
    }

    public enum Action {
        TERMINATE,
        TURN_ON,
        SHUTDOWN,
        REBOOT
    }
}
