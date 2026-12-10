// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.client.turtle;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.client.ModelLocation;
import dev.averagewebdev.ccpolyglot.api.client.TransformedModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModeller;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleModem;
import dev.averagewebdev.ccpolyglot.shared.util.DataComponentUtil;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

import java.util.stream.Stream;

/**
 * A {@link TurtleUpgradeModeller} for modems, providing different models depending on if the modem is on/off.
 */
public class TurtleModemModeller implements TurtleUpgradeModeller<TurtleModem> {
    @Override
    public TransformedModel getModel(TurtleModem upgrade, @Nullable ITurtleAccess turtle, TurtleSide side, DataComponentPatch data) {
        var active = DataComponentUtil.isPresent(data, ModRegistry.DataComponents.ON.get(), x -> x);

        var models = upgrade.advanced() ? ModemModels.ADVANCED : ModemModels.NORMAL;
        return side == TurtleSide.LEFT
            ? TransformedModel.of(active ? models.leftOnModel() : models.leftOffModel())
            : TransformedModel.of(active ? models.rightOnModel() : models.rightOffModel());
    }

    @Override
    public Stream<ResourceLocation> getDependencies() {
        return Stream.of(ModemModels.NORMAL, ModemModels.ADVANCED).flatMap(ModemModels::getDependencies);
    }

    private record ModemModels(
        ModelLocation leftOffModel, ModelLocation rightOffModel,
        ModelLocation leftOnModel, ModelLocation rightOnModel
    ) {
        private static final ModemModels NORMAL = create("normal");
        private static final ModemModels ADVANCED = create("advanced");

        private static ModemModels create(String type) {
            return new ModemModels(
                ModelLocation.ofResource(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_modem_" + type + "_off_left")),
                ModelLocation.ofResource(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_modem_" + type + "_off_right")),
                ModelLocation.ofResource(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_modem_" + type + "_on_left")),
                ModelLocation.ofResource(ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_modem_" + type + "_on_right"))
            );
        }

        private Stream<ResourceLocation> getDependencies() {
            return Stream.of(leftOffModel, rightOffModel, leftOnModel, rightOnModel).flatMap(ModelLocation::getDependencies);
        }
    }
}
