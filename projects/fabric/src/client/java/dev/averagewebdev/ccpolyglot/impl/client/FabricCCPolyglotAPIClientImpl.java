// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl.client;

import com.google.auto.service.AutoService;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModel;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;

import java.util.function.Function;

@AutoService(CCPolyglotAPIClientService.class)
public final class FabricCCPolyglotAPIClientImpl implements FabricCCPolyglotAPIClientService {
    private static final ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends TurtleUpgradeModel.Unbaked>> TURTLE_UPGRADE_MODELS = new ExtraCodecs.LateBoundIdMapper<>();
    private static final Codec<TurtleUpgradeModel.Unbaked> TURTLE_UPGRADE_CODEC = TURTLE_UPGRADE_MODELS.codec(Identifier.CODEC).dispatch(TurtleUpgradeModel.Unbaked::type, Function.identity());

    @Override
    public Codec<TurtleUpgradeModel.Unbaked> getTurtleUpgradeModelCodec() {
        return TURTLE_UPGRADE_CODEC;
    }

    @Override
    public void registerTurtleUpgradeModeller(Identifier id, MapCodec<? extends TurtleUpgradeModel.Unbaked> codec) {
        TURTLE_UPGRADE_MODELS.put(id, codec);
    }
}
