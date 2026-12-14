// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.network.server;

import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessage;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessages;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The player pressed one of the "Pocket Action" keys: the pocket computers they carry that registered the action get a
 * {@code pocket_action} event.
 *
 * @param action The action, from 1 to 4.
 */
public record PocketActionServerMessage(int action) implements NetworkMessage<ServerNetworkContext> {
    public static final StreamCodec<RegistryFriendlyByteBuf, PocketActionServerMessage> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, PocketActionServerMessage::action,
        PocketActionServerMessage::new
    );

    @Override
    public void handle(ServerNetworkContext context) {
        PocketComputerItem.pressAction(context.getSender(), action);
    }

    @Override
    public CustomPacketPayload.Type<PocketActionServerMessage> type() {
        return NetworkMessages.POCKET_ACTION;
    }
}
