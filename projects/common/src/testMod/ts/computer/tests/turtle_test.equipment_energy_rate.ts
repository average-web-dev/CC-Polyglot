// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A battery adds its rates to the turtle's (#133): one that shows none (it takes all it has room for) counts with the
// turtle's own rate. The turtle starts with 9000 fuel; slot 0 holds an empty cctest:battery (10000 FE).
import turtle from 'turtle';

// The defaults of a normal turtle: full in about 10 seconds.
test.eq(2000, turtle.getMaxChargeRate());
test.eq(2000, turtle.getMaxDischargeRate());
let own = turtle.getEnergyCapacity();

turtle.select(0);
turtle.equipModule();
test.eq(4000, turtle.getMaxChargeRate(), "the battery's rate is the turtle's");
test.eq(4000, turtle.getMaxDischargeRate());
test.eq(own + 10000, turtle.getEnergyCapacity());
test.eq(9000, turtle.getEnergy());

export {};
