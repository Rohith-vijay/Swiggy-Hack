package com.swiggy.gatewindows.windows;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "student_gate_windows")
public class StudentGateWindow {
    @Id
    private String id;
    private String title;
    private String campusId = "CAMPUS-KLU";
    private String gateId;
    private String gateName;
    private String windowId;
    private String windowLabel;
    private int startMinuteOffset;
    private int endMinuteOffset;
    private int cutoffMinuteOffset;
    private int maxItemCapacity = 15;
    private String chatGroupId;
    private String createdByStudentId;
    private String createdByStudentName;
    @Column(length = 2000)
    private String participantIdsCsv = "";
    private boolean seededDefault = false;
    private String status = "OPEN";
    private Instant createdAt = Instant.now();

    public StudentGateWindow() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCampusId() { return campusId; }
    public void setCampusId(String campusId) { this.campusId = campusId; }
    public String getGateId() { return gateId; }
    public void setGateId(String gateId) { this.gateId = gateId; }
    public String getGateName() { return gateName; }
    public void setGateName(String gateName) { this.gateName = gateName; }
    public String getWindowId() { return windowId; }
    public void setWindowId(String windowId) { this.windowId = windowId; }
    public String getWindowLabel() { return windowLabel; }
    public void setWindowLabel(String windowLabel) { this.windowLabel = windowLabel; }
    public int getStartMinuteOffset() { return startMinuteOffset; }
    public void setStartMinuteOffset(int startMinuteOffset) { this.startMinuteOffset = startMinuteOffset; }
    public int getEndMinuteOffset() { return endMinuteOffset; }
    public void setEndMinuteOffset(int endMinuteOffset) { this.endMinuteOffset = endMinuteOffset; }
    public int getCutoffMinuteOffset() { return cutoffMinuteOffset; }
    public void setCutoffMinuteOffset(int cutoffMinuteOffset) { this.cutoffMinuteOffset = cutoffMinuteOffset; }
    public int getMaxItemCapacity() { return maxItemCapacity; }
    public void setMaxItemCapacity(int maxItemCapacity) { this.maxItemCapacity = maxItemCapacity; }
    public String getChatGroupId() { return chatGroupId; }
    public void setChatGroupId(String chatGroupId) { this.chatGroupId = chatGroupId; }
    public String getCreatedByStudentId() { return createdByStudentId; }
    public void setCreatedByStudentId(String createdByStudentId) { this.createdByStudentId = createdByStudentId; }
    public String getCreatedByStudentName() { return createdByStudentName; }
    public void setCreatedByStudentName(String createdByStudentName) { this.createdByStudentName = createdByStudentName; }
    public String getParticipantIdsCsv() { return participantIdsCsv; }
    public void setParticipantIdsCsv(String participantIdsCsv) { this.participantIdsCsv = participantIdsCsv; }
    public boolean isSeededDefault() { return seededDefault; }
    public void setSeededDefault(boolean seededDefault) { this.seededDefault = seededDefault; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
