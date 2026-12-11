// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import com.mojang.serialization.JsonOps;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import dev.averagewebdev.ccpolyglot.test.shared.WithMinecraft;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@WithMinecraft
class FluidContainerTest {
    /** A container with one tank of a fixed capacity, like the turtle's tank. */
    private static final class OneTank implements FluidContainer {
        Fluid fluid = Fluids.EMPTY;
        long amount;
        final long capacity;

        OneTank(long capacity) {
            this.capacity = capacity;
        }

        OneTank(Fluid fluid, long amount, long capacity) {
            this(capacity);
            this.fluid = fluid;
            this.amount = amount;
        }

        @Override
        public List<Amount> tanks() {
            return List.of(new Amount(fluid, amount));
        }

        @Override
        public long capacity() {
            return capacity;
        }

        @Override
        public List<Long> tankCapacities() {
            return List.of(capacity);
        }

        @Override
        public long insert(Fluid fluid, long amount, boolean simulate) {
            if (this.amount > 0 && this.fluid != fluid) return 0;
            var inserted = Math.min(amount, capacity - this.amount);
            if (!simulate && inserted > 0) {
                this.fluid = fluid;
                this.amount += inserted;
            }
            return inserted;
        }

        @Override
        public Amount extract(@Nullable Fluid fluid, long amount, boolean simulate) {
            if (this.amount == 0 || (fluid != null && fluid != this.fluid)) return Amount.EMPTY;
            var extracted = new Amount(this.fluid, Math.min(amount, this.amount));
            if (!simulate) {
                this.amount -= extracted.amount();
                if (this.amount == 0) this.fluid = Fluids.EMPTY;
            }
            return extracted;
        }
    }

    @Test
    void movesUpToTheLimit() {
        var from = new OneTank(Fluids.WATER, 3000, 8000);
        var to = new OneTank(8000);

        assertEquals(new FluidContainer.Amount(Fluids.WATER, 1000), FluidContainer.move(from, to, 1000));
        assertEquals(2000, from.amount);
        assertEquals(1000, to.amount);
    }

    @Test
    void movesOnlyWhatFits() {
        var from = new OneTank(Fluids.LAVA, 3000, 8000);
        var to = new OneTank(Fluids.LAVA, 7500, 8000);

        assertEquals(new FluidContainer.Amount(Fluids.LAVA, 500), FluidContainer.move(from, to, Long.MAX_VALUE));
        assertEquals(2500, from.amount, "the rest stays in the source");
        assertEquals(8000, to.amount);
    }

    @Test
    void movesNothingIntoAnotherFluid() {
        var from = new OneTank(Fluids.WATER, 1000, 8000);
        var to = new OneTank(Fluids.LAVA, 1000, 8000);

        assertTrue(FluidContainer.move(from, to, 1000).isEmpty());
        assertEquals(1000, from.amount, "nothing was taken");
    }

    @Test
    void movesNothingFromAnEmptyContainer() {
        assertTrue(FluidContainer.move(new OneTank(8000), new OneTank(8000), 1000).isEmpty());
    }

    @Test
    void tankContentsRoundTrip() {
        var contents = TankContents.of(Fluids.LAVA, 2500);
        var json = TankContents.CODEC.encodeStart(JsonOps.INSTANCE, contents).getOrThrow();
        assertEquals(contents, TankContents.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
    }

    @Test
    void tankTakesOnlySourceFluids() {
        assertTrue(TankContents.accepts(Fluids.WATER));
        assertFalse(TankContents.accepts(Fluids.FLOWING_WATER));
        assertFalse(TankContents.accepts(Fluids.EMPTY));
        assertSame(TankContents.EMPTY, TankContents.of(Fluids.WATER, 0));
    }
}
