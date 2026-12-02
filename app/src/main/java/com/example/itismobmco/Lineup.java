package com.example.itismobmco;

import java.util.HashMap;
import java.util.Map;

/**
 * Boat lineup data model stored in Firebase Realtime Database under '/lineups/{practiceId}'.
 * Seat keys follow the convention "1L", "1R", ..., "10L", "10R".
 */
public class Lineup {
    private String practiceId;
    private boolean published;
    private SeatPaddler drummer;
    private SeatPaddler steerer;
    private Map<String, SeatPaddler> seats;
    private Map<String, SeatPaddler> reserves;
    private double leftWeight;
    private double rightWeight;
    private double frontWeight;
    private double backWeight;
    private long updatedAt;

    // Required empty constructor for Firebase Realtime Database deserialization
    public Lineup() {
        this.seats = new HashMap<>();
        this.reserves = new HashMap<>();
    }

    public Lineup(String practiceId) {
        this.practiceId = practiceId;
        this.published = false;
        this.seats = new HashMap<>();
        this.reserves = new HashMap<>();
        this.updatedAt = System.currentTimeMillis();
    }

    public String getPracticeId() {
        return practiceId;
    }

    public void setPracticeId(String practiceId) {
        this.practiceId = practiceId;
    }

    public boolean isPublished() {
        return published;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }

    public SeatPaddler getDrummer() {
        return drummer;
    }

    public void setDrummer(SeatPaddler drummer) {
        this.drummer = drummer;
    }

    public SeatPaddler getSteerer() {
        return steerer;
    }

    public void setSteerer(SeatPaddler steerer) {
        this.steerer = steerer;
    }

    public Map<String, SeatPaddler> getSeats() {
        if (seats == null) {
            seats = new HashMap<>();
        }
        return seats;
    }

    public void setSeats(Map<String, SeatPaddler> seats) {
        this.seats = seats != null ? seats : new HashMap<>();
    }

    public Map<String, SeatPaddler> getReserves() {
        if (reserves == null) {
            reserves = new HashMap<>();
        }
        return reserves;
    }

    public void setReserves(Map<String, SeatPaddler> reserves) {
        this.reserves = reserves != null ? reserves : new HashMap<>();
    }

    public double getLeftWeight() {
        return leftWeight;
    }

    public void setLeftWeight(double leftWeight) {
        this.leftWeight = leftWeight;
    }

    public double getRightWeight() {
        return rightWeight;
    }

    public void setRightWeight(double rightWeight) {
        this.rightWeight = rightWeight;
    }

    public double getFrontWeight() {
        return frontWeight;
    }

    public void setFrontWeight(double frontWeight) {
        this.frontWeight = frontWeight;
    }

    public double getBackWeight() {
        return backWeight;
    }

    public void setBackWeight(double backWeight) {
        this.backWeight = backWeight;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(long updatedAt) {
        this.updatedAt = updatedAt;
    }

    /**
     * Recomputes left, right, front (Rows 1-5), and back (Rows 6-10) total weights from seated paddlers.
     */
    public void computeMetrics() {
        double left = 0;
        double right = 0;
        double front = 0;
        double back = 0;

        for (int row = 1; row <= 10; row++) {
            SeatPaddler leftPaddler = getSeats().get(row + "L");
            if (leftPaddler != null) {
                left += leftPaddler.getWeight();
                if (row <= 5) {
                    front += leftPaddler.getWeight();
                } else {
                    back += leftPaddler.getWeight();
                }
            }

            SeatPaddler rightPaddler = getSeats().get(row + "R");
            if (rightPaddler != null) {
                right += rightPaddler.getWeight();
                if (row <= 5) {
                    front += rightPaddler.getWeight();
                } else {
                    back += rightPaddler.getWeight();
                }
            }
        }

        this.leftWeight = left;
        this.rightWeight = right;
        this.frontWeight = front;
        this.backWeight = back;
    }

    /**
     * Finds the seat key ("1L".."10R", "DRUMMER", "STEERER") assigned to a given user UID, or null.
     */
    public String findSeatKeyForUser(String uid) {
        if (uid == null || uid.isEmpty()) {
            return null;
        }
        if (drummer != null && uid.equals(drummer.getUid())) {
            return "DRUMMER";
        }
        if (steerer != null && uid.equals(steerer.getUid())) {
            return "STEERER";
        }
        for (int row = 1; row <= 10; row++) {
            String leftKey = row + "L";
            SeatPaddler leftPaddler = getSeats().get(leftKey);
            if (leftPaddler != null && uid.equals(leftPaddler.getUid())) {
                return leftKey;
            }
            String rightKey = row + "R";
            SeatPaddler rightPaddler = getSeats().get(rightKey);
            if (rightPaddler != null && uid.equals(rightPaddler.getUid())) {
                return rightKey;
            }
        }
        return null;
    }

    /**
     * Counts how many of the 20 paddler seats (1L..10R) are currently occupied.
     */
    public int countSeatedPaddlers() {
        int count = 0;
        for (int row = 1; row <= 10; row++) {
            if (getSeats().get(row + "L") != null) {
                count++;
            }
            if (getSeats().get(row + "R") != null) {
                count++;
            }
        }
        return count;
    }

    /**
     * Returns the tactical role label for a given row number (1-10).
     */
    public static String rowSectionLabel(int row) {
        if (row <= 2) {
            return "Stroker";
        } else if (row <= 8) {
            return "Engine";
        } else {
            return "Rocket";
        }
    }
}
