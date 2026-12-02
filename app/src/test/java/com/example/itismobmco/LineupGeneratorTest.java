package com.example.itismobmco;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests for LineupGenerator and Lineup balance calculations.
 */
public class LineupGeneratorTest {

    @Test
    public void generate_full20Crew_balancesWeightAndSides() {
        List<SeatPaddler> crew = new ArrayList<>();
        String[] sides = {"left", "right", "either", "left", "right"};
        String[] exps = {"advanced", "intermediate", "beginner", "advanced", "intermediate"};
        for (int i = 0; i < 20; i++) {
            crew.add(new SeatPaddler(
                    "u" + i,
                    "Paddler " + i,
                    55.0 + (i * 1.5),
                    sides[i % sides.length],
                    exps[i % exps.length]
            ));
        }

        Lineup lineup = LineupGenerator.generate("p1", crew, null, null, null);
        assertEquals(20, lineup.countSeatedPaddlers());
        assertEquals(0, lineup.getReserves().size());

        double lateralDiff = Math.abs(lineup.getLeftWeight() - lineup.getRightWeight());
        double trimDiff = Math.abs(lineup.getFrontWeight() - lineup.getBackWeight());
        assertTrue("Expected tight left/right balance, got diff=" + lateralDiff, lateralDiff <= 10.0);
        assertTrue("Expected tight front/back balance, got diff=" + trimDiff, trimDiff <= 15.0);
    }

    @Test
    public void generate_partial8Crew_balancesFrontAndBack() {
        List<SeatPaddler> crew = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            crew.add(new SeatPaddler("u" + i, "P" + i, 60.0 + i * 2, "either", "intermediate"));
        }

        Lineup lineup = LineupGenerator.generate("p2", crew, null, null, null);
        assertEquals(8, lineup.countSeatedPaddlers());
        assertTrue(lineup.getFrontWeight() > 0);
        assertTrue(lineup.getBackWeight() > 0);
        assertTrue(Math.abs(lineup.getLeftWeight() - lineup.getRightWeight()) <= 5.0);
        assertTrue(Math.abs(lineup.getFrontWeight() - lineup.getBackWeight()) <= 10.0);
    }

    @Test
    public void generate_over20Crew_movesOverflowToReserves() {
        List<SeatPaddler> crew = new ArrayList<>();
        for (int i = 0; i < 23; i++) {
            crew.add(new SeatPaddler("u" + i, "P" + i, 65.0 + i, "either", "beginner"));
        }

        Lineup lineup = LineupGenerator.generate("p3", crew, null, null, null);
        assertEquals(20, lineup.countSeatedPaddlers());
        assertEquals(3, lineup.getReserves().size());
        assertNotNull(lineup.findSeatKeyForUser("u0"));
    }
}
