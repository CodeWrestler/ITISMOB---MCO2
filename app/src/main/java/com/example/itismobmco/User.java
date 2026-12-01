package com.example.itismobmco;

/**
 * User data model for Firebase Realtime Database profile storage.
 */
public class User {
    private String uid;
    private String fullName;
    private String email;
    private String role; // "paddler" or "coach"
    private Double weight; // only for paddlers, null for coaches
    private String preferredSide; // "left", "right", or "either"
    private String experienceLevel; // "beginner", "intermediate", or "advanced"
    private long createdAt;

    // Required empty constructor for Firebase Realtime Database deserialization
    public User() {
    }

    public User(String uid, String fullName, String email, String role, Double weight, String preferredSide, String experienceLevel, long createdAt) {
        this.uid = uid;
        this.fullName = fullName;
        this.email = email;
        this.role = role;
        this.weight = weight;
        this.preferredSide = preferredSide;
        this.experienceLevel = experienceLevel;
        this.createdAt = createdAt;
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

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public Double getWeight() {
        return weight;
    }

    public void setWeight(Double weight) {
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

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
