// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl.client;

import com.google.auto.service.AutoService;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.api.client.turtle.RegisterTurtleModelEvent;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModel;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.neoforged.fml.ModLoader;

import java.util.function.Function;

@AutoService(CCPolyglotAPIClientService.class)
public final class ForgeCCPolyglotAPIClientImpl implements CCPolyglotAPIClientService {
    @Override
    public Codec<TurtleUpgradeModel.Unbaked> getTurtleUpgradeModelCodec() {
        var idMapper = new ExtraCodecs.LateBoundIdMapper<Identifier, MapCodec<? extends TurtleUpgradeModel.Unbaked>>();
        ModLoader.postEvent(new RegisterTurtleModelEvent(idMapper::put));
        return idMapper.codec(Identifier.CODEC).dispatch(TurtleUpgradeModel.Unbaked::type, Function.identity());
    }
}
