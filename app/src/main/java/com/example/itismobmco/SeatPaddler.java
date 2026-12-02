package com.example.itismobmco;

/**
 * Represents a paddler (or boat officer) placed in a seat or on the reserve bench in a Lineup.
 */
public class SeatPaddler {
    private String uid;
    private String fullName;
    private double weight;
    private String preferredSide; // "left", "right", or "either"
    private String experienceLevel; // "beginner", "intermediate", or "advanced"

    // Required empty constructor for Firebase Realtime Database deserialization
    public SeatPaddler() {
    }

    public SeatPaddler(String uid, String fullName, double weight, String preferredSide, String experienceLevel) {
        this.uid = uid;
        this.fullName = fullName;
        this.weight = weight;
        this.preferredSide = preferredSide;
        this.experienceLevel = experienceLevel;
    }

    /**
     * Converts a User profile into a SeatPaddler with safe defaults if optional fields are null.
     */
    public static SeatPaddler fromUser(User user) {
        if (user == null) {
            return null;
        }
        String uid = user.getUid() != null ? user.getUid() : "";
        String name = user.getFullName() != null && !user.getFullName().trim().isEmpty()
                ? user.getFullName().trim() : "Unnamed Paddler";
        double safeWeight = (user.getWeight() != null && user.getWeight() > 0) ? user.getWeight() : 65.0;
        String side = user.getPreferredSide() != null ? user.getPreferredSide().toLowerCase() : "either";
        String exp = user.getExperienceLevel() != null ? user.getExperienceLevel().toLowerCase() : "beginner";
        return new SeatPaddler(uid, name, safeWeight, side, exp);
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = weight;
    }

    public String getPreferredSide() {
        return preferredSide;
    }

    public void setPreferredSide(String preferredSide) {
        this.preferredSide = preferredSide;
    }

    public String getExperienceLevel() {
        return experienceLevel;
    }

    public void setExperienceLevel(String experienceLevel) {
        this.experienceLevel = experienceLevel;
    }
}
