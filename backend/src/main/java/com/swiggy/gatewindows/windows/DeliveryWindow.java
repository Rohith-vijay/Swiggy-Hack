package com.swiggy.gatewindows.windows;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "delivery_windows")
public class DeliveryWindow {
    @Id
    private String id;
    private String campusId;
    private String label;
    private int startMinuteOffset;
    private int endMinuteOffset;
    private int cutoffMinuteOffset;
    private boolean active = true;

    public DeliveryWindow() {}

    public DeliveryWindow(String id, String campusId, String label, int startMinuteOffset, int endMinuteOffset, int cutoffMinuteOffset) {
        this.id = id;
        this.campusId = campusId;
        this.label = label;
        this.startMinuteOffset = startMinuteOffset;
        this.endMinuteOffset = endMinuteOffset;
        this.cutoffMinuteOffset = cutoffMinuteOffset;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getCampusId() { return campusId; }
    public void setCampusId(String campusId) { this.campusId = campusId; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public int getStartMinuteOffset() { return startMinuteOffset; }
    public void setStartMinuteOffset(int startMinuteOffset) { this.startMinuteOffset = startMinuteOffset; }
    public int getEndMinuteOffset() { return endMinuteOffset; }
    public void setEndMinuteOffset(int endMinuteOffset) { this.endMinuteOffset = endMinuteOffset; }
    public int getCutoffMinuteOffset() { return cutoffMinuteOffset; }
    public void setCutoffMinuteOffset(int cutoffMinuteOffset) { this.cutoffMinuteOffset = cutoffMinuteOffset; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
