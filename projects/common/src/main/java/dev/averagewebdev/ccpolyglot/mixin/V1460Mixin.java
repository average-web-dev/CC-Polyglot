// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.mixin;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.datafixers.types.templates.TypeTemplate;
import dev.averagewebdev.ccpolyglot.shared.peripheral.diskdrive.DiskDriveBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.peripheral.printer.PrinterBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.util.datafix.schemas.NamespacedSchema;
import net.minecraft.util.datafix.schemas.V1460;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Register our item-contianing block entities.
 *
 * @see DiskDriveBlockEntity
 * @see PrinterBlockEntity
 * @see TurtleBlockEntity
 */
@Mixin(V1460.class)
class V1460Mixin {
    @Inject(at = @At("RETURN"), method = "registerBlockEntities")
    @SuppressWarnings("UnusedMethod")
    private void registerBlockEntities(Schema schema, CallbackInfoReturnable<Map<String, Supplier<TypeTemplate>>> ci) {
        var map = ci.getReturnValue();

        // Basic inventories
        cc_polyglot$registerTurtle(schema, map, "cc_polyglot:turtle_normal");
        cc_polyglot$registerTurtle(schema, map, "cc_polyglot:turtle_advanced");
        registerInventory(schema, map, "cc_polyglot:printer");

        // Disk drives contain a single item
        schema.register(map, "cc_polyglot:disk_drive", () -> DSL.optionalFields(
            "Item", References.ITEM_STACK.in(schema),
            "CustomName", References.TEXT_COMPONENT.in(schema)
        ));
    }

    // Prefixed: CC: Tweaked merges helpers of the same names into V1460, not all of them @Unique.
    @Unique
    private static TypeTemplate cc_polyglot$upgradeData(Schema schema) {
        return DSL.or(
            // Pre-1.20.5 we just use the upgrade ID.
            DSL.constType(NamespacedSchema.namespacedString()),
            // In newer versions this is represented as a component.
            DSL.optionalFields("components", References.DATA_COMPONENTS.in(schema))
        );
    }

    @Unique
    private static void cc_polyglot$registerTurtle(Schema schema, Map<String, Supplier<TypeTemplate>> map, String name) {
        schema.register(map, name, () -> DSL.optionalFields(
            "LeftUpgrade", cc_polyglot$upgradeData(schema),
            "RightUpgrade", cc_polyglot$upgradeData(schema),
            "Items", DSL.list(References.ITEM_STACK.in(schema))
        ));
    }

    @Shadow
    protected static void registerInventory(Schema schema, Map<String, Supplier<TypeTemplate>> map, String name) {
    }
}
