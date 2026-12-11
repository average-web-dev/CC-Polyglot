// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The "detail" objects returned by inventory, turtle, command and fluid methods are generated from their Java records
// (ItemBasicDetail, ItemDetail, BlockDetail, FluidBasicDetail, FluidDetail, EntityDetail in common/build/types/js),
// with an index signature for the fields other mods' detail providers add. Only what no record describes is here.

/** {@link BlockDetail} plus the block entity's data, as returned by `commands.getBlockInfo()`. */
interface BlockInfo extends BlockDetail {
    /** The block entity's NBT, if the block has one. */
    nbt?: Record<string, unknown>;
}
