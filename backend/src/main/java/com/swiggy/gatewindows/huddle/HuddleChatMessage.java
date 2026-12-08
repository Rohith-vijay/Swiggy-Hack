package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "huddle_chat_messages")
public class HuddleChatMessage {
    @Id
    private String id;
    private String hostelGroupId;
    private String senderName;
    private String role; // STUDENT, BOT, SYSTEM
    private String commandTag;
    @Column(length = 1200)
    private String messageText;
    @Column(length = 1200)
    private String badgeText;
    private Instant createdAt = Instant.now();

    public HuddleChatMessage() {}

    public HuddleChatMessage(String id, String hostelGroupId, String senderName, String role, String commandTag, String messageText, String badgeText) {
        this.id = id;
        this.hostelGroupId = hostelGroupId;
        this.senderName = senderName;
        this.role = role;
        this.commandTag = commandTag;
        this.messageText = messageText;
        this.badgeText = badgeText;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getHostelGroupId() { return hostelGroupId; }
    public void setHostelGroupId(String hostelGroupId) { this.hostelGroupId = hostelGroupId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getCommandTag() { return commandTag; }
    public void setCommandTag(String commandTag) { this.commandTag = commandTag; }
    public String getMessageText() { return messageText; }
    public void setMessageText(String messageText) { this.messageText = messageText; }
    public String getBadgeText() { return badgeText; }
    public void setBadgeText(String badgeText) { this.badgeText = badgeText; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
