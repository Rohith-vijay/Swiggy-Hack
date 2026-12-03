package com.swiggy.gatewindows.batches;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

@Entity
@Table(name = "route_stops")
public class RouteStop {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "batch_id")
    @JsonIgnore
    private Batch batch;

    private int sequenceNum;
    private String stopType; // RIDER_START, RESTAURANT_PICKUP, CAMPUS_GATE
    private String locationId;
    private String locationName;
    private double latitude;
    private double longitude;
    private int arrivalMinute;
    private int departureMinute;
    private String arrivalTimeStr;
    private String departureTimeStr;
    private int waitMinutes;
    private double legDistanceKm;
    private double cumulativeDistanceKm;
    private String orderIdsCsv;
    private String studentNamesCsv;

    public RouteStop() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Batch getBatch() { return batch; }
    public void setBatch(Batch batch) { this.batch = batch; }
    public int getSequenceNum() { return sequenceNum; }
    public void setSequenceNum(int sequenceNum) { this.sequenceNum = sequenceNum; }
    public String getStopType() { return stopType; }
    public void setStopType(String stopType) { this.stopType = stopType; }
    public String getLocationId() { return locationId; }
    public void setLocationId(String locationId) { this.locationId = locationId; }
    public String getLocationName() { return locationName; }
    public void setLocationName(String locationName) { this.locationName = locationName; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public int getArrivalMinute() { return arrivalMinute; }
    public void setArrivalMinute(int arrivalMinute) { this.arrivalMinute = arrivalMinute; }
    public int getDepartureMinute() { return departureMinute; }
    public void setDepartureMinute(int departureMinute) { this.departureMinute = departureMinute; }
    public String getArrivalTimeStr() { return arrivalTimeStr; }
    public void setArrivalTimeStr(String arrivalTimeStr) { this.arrivalTimeStr = arrivalTimeStr; }
    public String getDepartureTimeStr() { return departureTimeStr; }
    public void setDepartureTimeStr(String departureTimeStr) { this.departureTimeStr = departureTimeStr; }
    public int getWaitMinutes() { return waitMinutes; }
    public void setWaitMinutes(int waitMinutes) { this.waitMinutes = waitMinutes; }
    public double getLegDistanceKm() { return legDistanceKm; }
    public void setLegDistanceKm(double legDistanceKm) { this.legDistanceKm = legDistanceKm; }
    public double getCumulativeDistanceKm() { return cumulativeDistanceKm; }
    public void setCumulativeDistanceKm(double cumulativeDistanceKm) { this.cumulativeDistanceKm = cumulativeDistanceKm; }
    public String getOrderIdsCsv() { return orderIdsCsv; }
    public void setOrderIdsCsv(String orderIdsCsv) { this.orderIdsCsv = orderIdsCsv; }
    public String getStudentNamesCsv() { return studentNamesCsv; }
    public void setStudentNamesCsv(String studentNamesCsv) { this.studentNamesCsv = studentNamesCsv; }
}
