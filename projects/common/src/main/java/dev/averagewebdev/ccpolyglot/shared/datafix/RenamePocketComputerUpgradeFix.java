// SPDX-FileCopyrightText: 2025 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.datafix;

import com.mojang.datafixers.DataFix;
import com.mojang.datafixers.DataFixUtils;
import com.mojang.datafixers.TypeRewriteRule;
import com.mojang.datafixers.schemas.Schema;
import com.mojang.datafixers.types.Type;
import com.mojang.serialization.Dynamic;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import net.minecraft.util.datafix.fixes.DataComponentRemainderFix;
import net.minecraft.util.datafix.fixes.FoodToConsumableFix;
import net.minecraft.util.datafix.fixes.References;

import java.util.Map;
import java.util.function.Function;

/**
 * Renames {@code "cc_polyglot:pocket_upgrade"} to {@link ModRegistry.DataComponents#BACK_POCKET_UPGRADE
 * "cc_polyglot:back_pocket_upgrade"}.
 *
 * @see ComponentizationFixers#addComponents(Map, Schema)
 */
public final class RenamePocketComputerUpgradeFix extends DataFix {
    public static final int SCHEMA_VERSION = DataFixUtils.makeKey(4314, 0);

    public RenamePocketComputerUpgradeFix(Schema outputSchema) {
        super(outputSchema, true);
    }

    /**
     * Make a rewrite rule to rename a component.
     * <p>
     * We use {@link #writeFixAndRead(String, Type, Type, Function)} rather than
     * {@link #fixTypeEverywhereTyped(String, Type, Function)}, as the types don't neatly line up. This is consistent
     * with what {@link FoodToConsumableFix} does.
     * <p>
     * {@link DataComponentRemainderFix} <em>does</em> use {@code fixTypeEverywhereTyped}. However, none of the
     * components it references are in the component map, so don't cause the type to change!
     *
     * @return The constructed rewrite rule.
     */
    @Override
    protected TypeRewriteRule makeRule() {
        var input = getInputSchema().getType(References.DATA_COMPONENTS);
        var output = getOutputSchema().getType(References.DATA_COMPONENTS);
        Function<Dynamic<?>, Dynamic<?>> rename = dynamic -> dynamic.renameField("cc_polyglot:pocket_upgrade", "cc_polyglot:back_pocket_upgrade");

        // CC: Tweaked renames its own pocket upgrade at the same version, also changing the components' type. A fix
        // only applies to its input type, so whichever of the two runs second (the mixins' order varies) finds the
        // components already of the output type: rename there too (our old component is still in the remainder).
        // DFU compares rewrite functions by name, so the names are our own.
        return TypeRewriteRule.seq(
            writeFixAndRead("CC: Polyglot pocket upgrade rename", input, output, rename),
            writeFixAndRead("CC: Polyglot pocket upgrade rename (after another fix)", output, output, rename)
        );
    }
}
