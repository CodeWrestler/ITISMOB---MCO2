package com.example.itismobmco;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Generates a balanced dragonboat lineup (up to 20 paddlers in Rows 1-10, Left & Right)
 * from confirmed paddlers based on:
 * 1. Preferred side ("left", "right", "either")
 * 2. Left vs Right weight balance
 * 3. Front (Rows 1-5) vs Back (Rows 6-10) trim balance
 * 4. Experience level (experienced paddlers placed in Stroker Rows 1-2, heavier paddlers in Engine Room Rows 3-8)
 */
public final class LineupGenerator {

    private static final int MAX_BOAT_PADDLERS = 20;
    private static final int MAX_PER_SIDE = 10;

    // Symmetric front/back row pairs so partial boats remain balanced front-to-back
    private static final int[][] SYMMETRIC_ROW_PAIRS = {
            {1, 6},
            {3, 8},
            {4, 7},
            {2, 9},
            {5, 10}
    };

    private LineupGenerator() {
    }

    /**
     * Builds a balanced Lineup from confirmed ("Yes") paddlers and optional reserves/officers.
     */
    public static Lineup generate(String practiceId,
                                  List<SeatPaddler> confirmedPaddlers,
                                  List<SeatPaddler> reservePaddlers,
                                  SeatPaddler drummer,
                                  SeatPaddler steerer) {
        Lineup lineup = new Lineup(practiceId);
        lineup.setDrummer(drummer);
        lineup.setSteerer(steerer);

        List<SeatPaddler> pool = new ArrayList<>();
        if (confirmedPaddlers != null) {
            for (SeatPaddler p : confirmedPaddlers) {
                if (p != null) {
                    pool.add(p);
                }
            }
        }

        // Put any confirmed paddlers beyond 20 into reserves
        List<SeatPaddler> toSeat = new ArrayList<>();
        List<SeatPaddler> allReserves = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            if (i < MAX_BOAT_PADDLERS) {
                toSeat.add(pool.get(i));
            } else {
                allReserves.add(pool.get(i));
            }
        }
        if (reservePaddlers != null) {
            for (SeatPaddler r : reservePaddlers) {
                if (r != null) {
                    allReserves.add(r);
                }
            }
        }

        // Step 1: Partition into Left, Right, and Either preference groups (heaviest first)
        List<SeatPaddler> leftPref = new ArrayList<>();
        List<SeatPaddler> rightPref = new ArrayList<>();
        List<SeatPaddler> eitherPref = new ArrayList<>();

        for (SeatPaddler p : toSeat) {
            String side = normalizeSide(p.getPreferredSide());
            if ("left".equals(side)) {
                leftPref.add(p);
            } else if ("right".equals(side)) {
                rightPref.add(p);
            } else {
                eitherPref.add(p);
            }
        }

        Comparator<SeatPaddler> byWeightDesc = (a, b) -> {
            int cmp = Double.compare(b.getWeight(), a.getWeight());
            if (cmp != 0) {
                return cmp;
            }
            return Integer.compare(experienceScore(b.getExperienceLevel()), experienceScore(a.getExperienceLevel()));
        };

        Collections.sort(leftPref, byWeightDesc);
        Collections.sort(rightPref, byWeightDesc);
        Collections.sort(eitherPref, byWeightDesc);

        int maxSideCount = Math.min(MAX_PER_SIDE, (toSeat.size() + 1) / 2);
        List<SeatPaddler> leftCrew = new ArrayList<>();
        List<SeatPaddler> rightCrew = new ArrayList<>();

        // Place side-specific paddlers up to maxSideCount; lightest overflow spills to opposite side
        for (SeatPaddler p : leftPref) {
            if (leftCrew.size() < maxSideCount) {
                leftCrew.add(p);
            } else {
                rightCrew.add(p);
            }
        }
        for (SeatPaddler p : rightPref) {
            if (rightCrew.size() < maxSideCount) {
                rightCrew.add(p);
            } else {
                leftCrew.add(p);
            }
        }

        // Step 2: Assign "either" paddlers greedily to balance Left vs Right total weight
        double leftSum = sumWeights(leftCrew);
        double rightSum = sumWeights(rightCrew);

        for (SeatPaddler p : eitherPref) {
            boolean leftFull = leftCrew.size() >= maxSideCount;
            boolean rightFull = rightCrew.size() >= maxSideCount;

            if (leftFull) {
                rightCrew.add(p);
                rightSum += p.getWeight();
            } else if (rightFull) {
                leftCrew.add(p);
                leftSum += p.getWeight();
            } else if (leftSum < rightSum) {
                leftCrew.add(p);
                leftSum += p.getWeight();
            } else if (rightSum < leftSum) {
                rightCrew.add(p);
                rightSum += p.getWeight();
            } else if (leftCrew.size() <= rightCrew.size()) {
                leftCrew.add(p);
                leftSum += p.getWeight();
            } else {
                rightCrew.add(p);
                rightSum += p.getWeight();
            }
        }

        // Step 3: Polish Left vs Right weight by swapping "either" paddlers across sides if beneficial
        polishLeftRightBalance(leftCrew, rightCrew);

        // Step 4: Assign each side's paddlers to balanced Front (Rows 1-5) and Back (Rows 6-10) seats
        Map<String, SeatPaddler> seatMap = new HashMap<>();
        assignSideSeats(leftCrew, "L", seatMap);
        assignSideSeats(rightCrew, "R", seatMap);

        lineup.setSeats(seatMap);

        Map<String, SeatPaddler> reserveMap = new HashMap<>();
        for (int i = 0; i < allReserves.size(); i++) {
            SeatPaddler r = allReserves.get(i);
            String key = (r.getUid() != null && !r.getUid().isEmpty()) ? r.getUid() : ("reserve_" + i);
            reserveMap.put(key, r);
        }
        lineup.setReserves(reserveMap);
        lineup.computeMetrics();
        lineup.setUpdatedAt(System.currentTimeMillis());

        return lineup;
    }

    /**
     * Re-balances an existing Lineup in place using all currently seated and reserve paddlers.
     */
    public static void rebalance(Lineup lineup) {
        if (lineup == null) {
            return;
        }
        List<SeatPaddler> allPaddlers = new ArrayList<>();
        for (int row = 1; row <= 10; row++) {
            SeatPaddler l = lineup.getSeats().get(row + "L");
            if (l != null) {
                allPaddlers.add(l);
            }
            SeatPaddler r = lineup.getSeats().get(row + "R");
            if (r != null) {
                allPaddlers.add(r);
            }
        }
        List<SeatPaddler> reserves = new ArrayList<>(lineup.getReserves().values());
        Lineup rebalanced = generate(lineup.getPracticeId(), allPaddlers, reserves, lineup.getDrummer(), lineup.getSteerer());
        lineup.setSeats(rebalanced.getSeats());
        lineup.setReserves(rebalanced.getReserves());
        lineup.computeMetrics();
        lineup.setUpdatedAt(System.currentTimeMillis());
    }

    private static void polishLeftRightBalance(List<SeatPaddler> leftCrew, List<SeatPaddler> rightCrew) {
        for (int iter = 0; iter < 20; iter++) {
            double leftSum = sumWeights(leftCrew);
            double rightSum = sumWeights(rightCrew);
            double currentDiff = Math.abs(leftSum - rightSum);

            int bestL = -1;
            int bestR = -1;
            double bestDiff = currentDiff;

            for (int i = 0; i < leftCrew.size(); i++) {
                SeatPaddler lp = leftCrew.get(i);
                if (!"either".equals(normalizeSide(lp.getPreferredSide()))) {
                    continue;
                }
                for (int j = 0; j < rightCrew.size(); j++) {
                    SeatPaddler rp = rightCrew.get(j);
                    if (!"either".equals(normalizeSide(rp.getPreferredSide()))) {
                        continue;
                    }
                    double newLeft = leftSum - lp.getWeight() + rp.getWeight();
                    double newRight = rightSum - rp.getWeight() + lp.getWeight();
                    double newDiff = Math.abs(newLeft - newRight);
                    if (newDiff + 0.01 < bestDiff) {
                        bestDiff = newDiff;
                        bestL = i;
                        bestR = j;
                    }
                }
            }

            if (bestL == -1) {
                break;
            }
            SeatPaddler temp = leftCrew.get(bestL);
            leftCrew.set(bestL, rightCrew.get(bestR));
            rightCrew.set(bestR, temp);
        }
    }

    private static void assignSideSeats(List<SeatPaddler> sideCrew, String sideSuffix, Map<String, SeatPaddler> seatMap) {
        if (sideCrew.isEmpty()) {
            return;
        }

        // Determine which rows on this side will be occupied, pairing Front (1-5) and Back (6-10)
        List<Integer> selectedRows = new ArrayList<>();
        for (int[] pair : SYMMETRIC_ROW_PAIRS) {
            if (selectedRows.size() < sideCrew.size()) {
                selectedRows.add(pair[0]);
            }
            if (selectedRows.size() < sideCrew.size()) {
                selectedRows.add(pair[1]);
            }
        }

        List<Integer> frontRows = new ArrayList<>();
        List<Integer> backRows = new ArrayList<>();
        for (int row : selectedRows) {
            if (row <= 5) {
                frontRows.add(row);
            } else {
                backRows.add(row);
            }
        }

        // Sort sideCrew heaviest first and greedily balance Front vs Back weight
        List<SeatPaddler> sortedByWeight = new ArrayList<>(sideCrew);
        Collections.sort(sortedByWeight, (a, b) -> Double.compare(b.getWeight(), a.getWeight()));

        List<SeatPaddler> frontCrew = new ArrayList<>();
        List<SeatPaddler> backCrew = new ArrayList<>();
        double frontSum = 0;
        double backSum = 0;

        for (SeatPaddler p : sortedByWeight) {
            boolean frontFull = frontCrew.size() >= frontRows.size();
            boolean backFull = backCrew.size() >= backRows.size();

            if (frontFull) {
                backCrew.add(p);
                backSum += p.getWeight();
            } else if (backFull) {
                frontCrew.add(p);
                frontSum += p.getWeight();
            } else if (frontSum <= backSum) {
                frontCrew.add(p);
                frontSum += p.getWeight();
            } else {
                backCrew.add(p);
                backSum += p.getWeight();
            }
        }

        // Local swap polish between Front and Back to minimize trim difference
        polishFrontBackBalance(frontCrew, backCrew);

        // Tactical row placement inside Front (Rows 1-2 = highest experience Strokers; Rows 3-5 = heaviest Engine)
        Collections.sort(frontRows); // ascending: 1, 2, 3, 4, 5
        placeFrontTactically(frontRows, frontCrew, sideSuffix, seatMap);

        // Tactical row placement inside Back (Rows 6-8 = heaviest Engine; Rows 9-10 = Rockets)
        Collections.sort(backRows); // ascending: 6, 7, 8, 9, 10
        placeBackTactically(backRows, backCrew, sideSuffix, seatMap);
    }

    private static void polishFrontBackBalance(List<SeatPaddler> frontCrew, List<SeatPaddler> backCrew) {
        for (int iter = 0; iter < 20; iter++) {
            double frontSum = sumWeights(frontCrew);
            double backSum = sumWeights(backCrew);
            double currentDiff = Math.abs(frontSum - backSum);

            int bestF = -1;
            int bestB = -1;
            double bestDiff = currentDiff;

            for (int i = 0; i < frontCrew.size(); i++) {
                SeatPaddler fp = frontCrew.get(i);
                for (int j = 0; j < backCrew.size(); j++) {
                    SeatPaddler bp = backCrew.get(j);
                    double newFront = frontSum - fp.getWeight() + bp.getWeight();
                    double newBack = backSum - bp.getWeight() + fp.getWeight();
                    double newDiff = Math.abs(newFront - newBack);
                    if (newDiff + 0.01 < bestDiff) {
                        bestDiff = newDiff;
                        bestF = i;
                        bestB = j;
                    }
                }
            }

            if (bestF == -1) {
                break;
            }
            SeatPaddler temp = frontCrew.get(bestF);
            frontCrew.set(bestF, backCrew.get(bestB));
            backCrew.set(bestB, temp);
        }
    }

    private static void placeFrontTactically(List<Integer> frontRows, List<SeatPaddler> frontCrew,
                                             String sideSuffix, Map<String, SeatPaddler> seatMap) {
        List<SeatPaddler> remaining = new ArrayList<>(frontCrew);
        List<Integer> strokerRows = new ArrayList<>();
        List<Integer> engineRows = new ArrayList<>();

        for (int row : frontRows) {
            if (row <= 2) {
                strokerRows.add(row);
            } else {
                engineRows.add(row);
            }
        }

        // Highest experience first for Stroker rows (Rows 1-2)
        Collections.sort(remaining, (a, b) -> {
            int expCmp = Integer.compare(experienceScore(b.getExperienceLevel()), experienceScore(a.getExperienceLevel()));
            if (expCmp != 0) {
                return expCmp;
            }
            return Double.compare(a.getWeight(), b.getWeight());
        });

        for (int row : strokerRows) {
            if (!remaining.isEmpty()) {
                seatMap.put(row + sideSuffix, remaining.remove(0));
            }
        }

        // Heaviest first for Engine rows (Rows 3-5)
        Collections.sort(remaining, (a, b) -> Double.compare(b.getWeight(), a.getWeight()));
        // Place heavier closer to Row 5 / center of boat (reverse engineRows: 5, 4, 3 or 3, 4, 5)
        for (int i = 0; i < engineRows.size() && !remaining.isEmpty(); i++) {
            int row = engineRows.get(engineRows.size() - 1 - i);
            seatMap.put(row + sideSuffix, remaining.remove(0));
        }
    }

    private static void placeBackTactically(List<Integer> backRows, List<SeatPaddler> backCrew,
                                            String sideSuffix, Map<String, SeatPaddler> seatMap) {
        // Heaviest first -> closest to center Engine Room (Rows 6, 7, 8), lighter -> Rockets (9, 10)
        List<SeatPaddler> sorted = new ArrayList<>(backCrew);
        Collections.sort(sorted, (a, b) -> Double.compare(b.getWeight(), a.getWeight()));
        for (int i = 0; i < backRows.size() && i < sorted.size(); i++) {
            seatMap.put(backRows.get(i) + sideSuffix, sorted.get(i));
        }
    }

    private static double sumWeights(List<SeatPaddler> paddlers) {
        double total = 0;
        for (SeatPaddler p : paddlers) {
            total += p.getWeight();
        }
        return total;
    }

    private static String normalizeSide(String side) {
        if (side == null) {
            return "either";
        }
        String s = side.trim().toLowerCase();
        if ("left".equals(s) || "right".equals(s)) {
            return s;
        }
        return "either";
    }

    private static int experienceScore(String level) {
        if (level == null) {
            return 1;
        }
        String s = level.trim().toLowerCase();
        if ("advanced".equals(s)) {
            return 3;
        } else if ("intermediate".equals(s)) {
            return 2;
        }
        return 1;
    }
}
