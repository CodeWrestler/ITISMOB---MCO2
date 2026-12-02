package com.example.itismobmco;

/**
 * Practice or race session data model for Firebase Realtime Database storage under '/practices'.
 */
public class Practice {
    private String practiceId;
    private String eventType; // "practice" or "race"
    private String title;
    private String date;
    private String time;
    private String venue;
    private String rsvpDeadline;
    private String boatCapacity;
    private String notes;
    private String createdBy;
    private long createdAt;

    // Required empty constructor for Firebase Realtime Database deserialization
    public Practice() {
    }

    public Practice(String practiceId, String eventType, String title, String date, String time,
                    String venue, String rsvpDeadline, String boatCapacity, String notes,
                    String createdBy, long createdAt) {
        this.practiceId = practiceId;
        this.eventType = eventType;
        this.title = title;
        this.date = date;
        this.time = time;
        this.venue = venue;
        this.rsvpDeadline = rsvpDeadline;
        this.boatCapacity = boatCapacity;
        this.notes = notes;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public String getPracticeId() {
        return practiceId;
    }

    public void setPracticeId(String practiceId) {
        this.practiceId = practiceId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getTime() {
        return time;
    }

    public void setTime(String time) {
        this.time = time;
    }

    public String getVenue() {
        return venue;
    }

    public void setVenue(String venue) {
        this.venue = venue;
    }

    public String getRsvpDeadline() {
        return rsvpDeadline;
    }

    public void setRsvpDeadline(String rsvpDeadline) {
        this.rsvpDeadline = rsvpDeadline;
    }

    public String getBoatCapacity() {
        return boatCapacity;
    }

    public void setBoatCapacity(String boatCapacity) {
        this.boatCapacity = boatCapacity;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }
}
