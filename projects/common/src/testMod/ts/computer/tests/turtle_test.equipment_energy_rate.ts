// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A battery adds its rates to the turtle's (#133): one that shows none (it takes all it has room for) counts with the
// turtle's own rate. The turtle starts with 9000 fuel; slot 0 holds an empty cctest:battery (10000 FE), slot 1 an
// cctest:energy_drill (an energy tool, which never counts).
import turtle from 'turtle';

// The defaults of a normal turtle: full in about 10 seconds.
test.eq(2000, turtle.getMaxChargeRate());
test.eq(2000, turtle.getMaxDischargeRate());
let own = turtle.getEnergyCapacity();

turtle.select(0);
test.eq(true, turtle.equipLeft(), 'equip the battery');
test.eq(4000, turtle.getMaxChargeRate(), "the battery's rate is the turtle's");
test.eq(4000, turtle.getMaxDischargeRate());
test.eq(own + 10000, turtle.getEnergyCapacity());
test.eq(9000, turtle.getEnergy());

turtle.select(1);
test.eq(true, turtle.equipRight(), 'equip the energy drill');
test.eq(4000, turtle.getMaxChargeRate(), 'an energy tool adds no rate');
test.eq(own + 10000, turtle.getEnergyCapacity(), 'and no capacity');

export {};
