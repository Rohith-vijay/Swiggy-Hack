package com.swiggy.gatewindows.riders;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "simulated_delivery_partners")
public class SimulatedRider {
    @Id
    private String id;
    private String name;
    private String vehicleType = "TWO_WHEELER";
    private int carryingCapacity = 3;
    private double currentLat;
    private double currentLng;
    private int availableFromMinute = 0;
    private String status = "AVAILABLE";
    private boolean simulated = true;

    public SimulatedRider() {}

    public SimulatedRider(String id, String name, int carryingCapacity, double currentLat, double currentLng, int availableFromMinute) {
        this.id = id;
        this.name = name;
        this.carryingCapacity = carryingCapacity;
        this.currentLat = currentLat;
        this.currentLng = currentLng;
        this.availableFromMinute = availableFromMinute;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getVehicleType() { return vehicleType; }
    public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }
    public int getCarryingCapacity() { return carryingCapacity; }
    public void setCarryingCapacity(int carryingCapacity) { this.carryingCapacity = carryingCapacity; }
    public double getCurrentLat() { return currentLat; }
    public void setCurrentLat(double currentLat) { this.currentLat = currentLat; }
    public double getCurrentLng() { return currentLng; }
    public void setCurrentLng(double currentLng) { this.currentLng = currentLng; }
    public int getAvailableFromMinute() { return availableFromMinute; }
    public void setAvailableFromMinute(int availableFromMinute) { this.availableFromMinute = availableFromMinute; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isSimulated() { return simulated; }
    public void setSimulated(boolean simulated) { this.simulated = simulated; }
}
