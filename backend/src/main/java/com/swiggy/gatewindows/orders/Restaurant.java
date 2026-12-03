package com.swiggy.gatewindows.orders;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "restaurants")
public class Restaurant {
    @Id
    private String id;
    private String swiggyRestaurantId;
    private String name;
    private String cuisineSummary;
    private String areaName;
    private double latitude;
    private double longitude;
    private int avgPrepMinutes;
    private double rating;
    private int costForTwoInr;
    private boolean vegOnly = false;
    private String availabilityStatus = "OPEN";
    private String corridorTag;
    private String dataSource = "SIMULATED_DEMO";

    public Restaurant() {}

    public Restaurant(String id, String name, String cuisineSummary, String areaName, double latitude, double longitude,
                      int avgPrepMinutes, double rating, int costForTwoInr, String corridorTag) {
        this.id = id;
        this.name = name;
        this.cuisineSummary = cuisineSummary;
        this.areaName = areaName;
        this.latitude = latitude;
        this.longitude = longitude;
        this.avgPrepMinutes = avgPrepMinutes;
        this.rating = rating;
        this.costForTwoInr = costForTwoInr;
        this.corridorTag = corridorTag;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getSwiggyRestaurantId() { return swiggyRestaurantId; }
    public void setSwiggyRestaurantId(String swiggyRestaurantId) { this.swiggyRestaurantId = swiggyRestaurantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCuisineSummary() { return cuisineSummary; }
    public void setCuisineSummary(String cuisineSummary) { this.cuisineSummary = cuisineSummary; }
    public String getAreaName() { return areaName; }
    public void setAreaName(String areaName) { this.areaName = areaName; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public int getAvgPrepMinutes() { return avgPrepMinutes; }
    public void setAvgPrepMinutes(int avgPrepMinutes) { this.avgPrepMinutes = avgPrepMinutes; }
    public double getRating() { return rating; }
    public void setRating(double rating) { this.rating = rating; }
    public int getCostForTwoInr() { return costForTwoInr; }
    public void setCostForTwoInr(int costForTwoInr) { this.costForTwoInr = costForTwoInr; }
    public boolean isVegOnly() { return vegOnly; }
    public void setVegOnly(boolean vegOnly) { this.vegOnly = vegOnly; }
    public String getAvailabilityStatus() { return availabilityStatus; }
    public void setAvailabilityStatus(String availabilityStatus) { this.availabilityStatus = availabilityStatus; }
    public String getCorridorTag() { return corridorTag; }
    public void setCorridorTag(String corridorTag) { this.corridorTag = corridorTag; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
}
