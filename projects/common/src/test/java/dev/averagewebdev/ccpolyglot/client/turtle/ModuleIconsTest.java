// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.turtle;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ModuleIconsTest {
    private static final float PIXEL = 1 / 16f;
    private static final float EPSILON = 1e-5f;

    @Test
    void noSlotsNoButtons() {
        assertTrue(ModuleIcons.layout(0).isEmpty());
    }

    @Test
    void gridGrowsWithTheSlots() {
        assertEquals(4 * PIXEL, ModuleIcons.layout(2).getFirst().size(), EPSILON, "2 × 2 of 4 px");
        assertEquals(4 * PIXEL, ModuleIcons.layout(4).getFirst().size(), EPSILON);
        assertEquals((10 / 3f - 1) * PIXEL, ModuleIcons.layout(5).getFirst().size(), EPSILON, "3 × 3");
        assertEquals(2 * PIXEL, ModuleIcons.layout(10).getFirst().size(), EPSILON, "4 × 4 of 2 px");
    }

    @Test
    void oneButtonPerSlotAtMostSixteen() {
        assertEquals(2, ModuleIcons.layout(2).size());
        assertEquals(9, ModuleIcons.layout(9).size());
        assertEquals(16, ModuleIcons.layout(32).size());
        for (var i = 0; i < 16; i++) assertEquals(i, ModuleIcons.layout(32).get(i).slot());
    }

    @Test
    void slotsRunLeftToRightBackToFront() {
        // Seen from the front (-z), the turtle's left (+x) is on the left and its back (+z) at the top.
        var cells = ModuleIcons.layout(4);
        assertTrue(cells.get(0).centreX() > cells.get(1).centreX(), "Slot 1 right of slot 0");
        assertEquals(cells.get(0).centreZ(), cells.get(1).centreZ(), EPSILON, "In one row");
        assertTrue(cells.get(2).centreZ() < cells.get(0).centreZ(), "The second row is nearer the front");
    }

    @Test
    void buttonsStayOnTheTopFace() {
        for (var slots : new int[]{ 1, 4, 9, 16 }) {
            for (var cell : ModuleIcons.layout(slots)) {
                var corner = cell.buttonTransform().transformPosition(new Vector3f(0, 0, 0));
                var opposite = cell.buttonTransform().transformPosition(new Vector3f(1, 1, 1));
                assertTrue(corner.x() >= 2 * PIXEL - EPSILON && opposite.x() <= 14 * PIXEL + EPSILON, "Across the top face");
                assertTrue(corner.z() >= 2 * PIXEL - EPSILON && opposite.z() <= 13 * PIXEL + EPSILON, "Front to back on the top face");
                assertEquals(14 * PIXEL, corner.y(), EPSILON, "On the top");
            }
        }
    }

    @Test
    void iconLiesOnItsButtonFacingUp() {
        var cell = ModuleIcons.layout(2).getFirst();
        var icon = cell.iconTransform();
        var centre = icon.transformPosition(new Vector3f(0, 0, 0));
        assertEquals(cell.centreX(), centre.x(), EPSILON);
        assertEquals(cell.centreZ(), centre.z(), EPSILON);
        assertTrue(centre.y() > 14 * PIXEL, "Above the top face");

        var up = icon.transformDirection(new Vector3f(0, 1, 0)).normalize();
        assertEquals(1, up.z(), EPSILON, "The icon's top points to the turtle's back");
        var facing = icon.transformDirection(new Vector3f(0, 0, 1)).normalize();
        assertEquals(1, facing.y(), EPSILON, "The icon faces up");
    }

    @Test
    void backItemHangsBehindTheBackpack() {
        var back = ModuleIcons.backTransform();
        var centre = back.transformPosition(new Vector3f(0, 0, 0));
        assertEquals(0.5f, centre.x(), EPSILON, "Centred across the back");
        assertTrue(centre.z() >= 15 * PIXEL, "Behind the backpack");

        var edge = back.transformPosition(new Vector3f(0.5f, 0.5f, 0)).sub(centre);
        assertEquals(4 * PIXEL, Math.abs(edge.x()), EPSILON, "8 px wide");
        assertEquals(4 * PIXEL, Math.abs(edge.y()), EPSILON, "8 px high");
    }
}
