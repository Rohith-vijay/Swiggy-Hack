package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "huddle_mess_ratings")
public class MessRating {
    @Id
    private String id;
    private String hostelGroupId;
    private String mealSlot = "DINNER";
    private String memberName;
    private int score;
    private String comment;
    private Instant createdAt = Instant.now();

    public MessRating() {}

    public MessRating(String id, String hostelGroupId, String memberName, int score, String comment) {
        this.id = id;
        this.hostelGroupId = hostelGroupId;
        this.memberName = memberName;
        this.score = score;
        this.comment = comment;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getHostelGroupId() { return hostelGroupId; }
    public void setHostelGroupId(String hostelGroupId) { this.hostelGroupId = hostelGroupId; }
    public String getMealSlot() { return mealSlot; }
    public void setMealSlot(String mealSlot) { this.mealSlot = mealSlot; }
    public String getMemberName() { return memberName; }
    public void setMemberName(String memberName) { this.memberName = memberName; }
    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
