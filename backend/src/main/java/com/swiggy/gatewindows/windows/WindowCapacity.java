package com.swiggy.gatewindows.windows;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "window_capacity")
public class WindowCapacity {
    @Id
    private String id;
    private String gateId;
    private String windowId;
    private int maxOrders;
    private int maxRiders;
    private int bookedOrders = 0;

    public WindowCapacity() {}

    public WindowCapacity(String id, String gateId, String windowId, int maxOrders, int maxRiders, int bookedOrders) {
        this.id = id;
        this.gateId = gateId;
        this.windowId = windowId;
        this.maxOrders = maxOrders;
        this.maxRiders = maxRiders;
        this.bookedOrders = bookedOrders;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getGateId() { return gateId; }
    public void setGateId(String gateId) { this.gateId = gateId; }
    public String getWindowId() { return windowId; }
    public void setWindowId(String windowId) { this.windowId = windowId; }
    public int getMaxOrders() { return maxOrders; }
    public void setMaxOrders(int maxOrders) { this.maxOrders = maxOrders; }
    public int getMaxRiders() { return maxRiders; }
    public void setMaxRiders(int maxRiders) { this.maxRiders = maxRiders; }
    public int getBookedOrders() { return bookedOrders; }
    public void setBookedOrders(int bookedOrders) { this.bookedOrders = bookedOrders; }
}
