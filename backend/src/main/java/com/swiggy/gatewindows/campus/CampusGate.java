package com.swiggy.gatewindows.campus;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "campus_gates")
public class CampusGate {
    @Id
    private String id;
    private String campusId;
    private String name;
    private String code;
    private double latitude;
    private double longitude;
    private String pickupInstructions;
    private boolean active = true;

    public CampusGate() {}

    public CampusGate(String id, String campusId, String name, String code, double latitude, double longitude, String pickupInstructions) {
        this.id = id;
        this.campusId = campusId;
        this.name = name;
        this.code = code;
        this.latitude = latitude;
        this.longitude = longitude;
        this.pickupInstructions = pickupInstructions;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getCampusId() { return campusId; }
    public void setCampusId(String campusId) { this.campusId = campusId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public String getPickupInstructions() { return pickupInstructions; }
    public void setPickupInstructions(String pickupInstructions) { this.pickupInstructions = pickupInstructions; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
