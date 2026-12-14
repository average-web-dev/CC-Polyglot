// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.network.server;

import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessage;
import dev.averagewebdev.ccpolyglot.shared.network.NetworkMessages;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerEventHooks;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The player left-clicked into the air (#104 P6). Only the client knows a click hit nothing: vanilla sends the server
 * a swing, which other actions send too. The server checks the click ({@link PlayerEventHooks#onAttackAir}) before
 * the pocket computers the player carries get {@code player_attack}.
 */
public record PlayerAttackAirServerMessage() implements NetworkMessage<ServerNetworkContext> {
    public static final StreamCodec<RegistryFriendlyByteBuf, PlayerAttackAirServerMessage> STREAM_CODEC =
        StreamCodec.unit(new PlayerAttackAirServerMessage());

    @Override
    public void handle(ServerNetworkContext context) {
        PlayerEventHooks.onAttackAir(context.getSender());
    }

    @Override
    public CustomPacketPayload.Type<PlayerAttackAirServerMessage> type() {
        return NetworkMessages.PLAYER_ATTACK_AIR;
    }
}
