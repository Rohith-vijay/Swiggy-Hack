package com.swiggy.gatewindows.campus;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "campuses")
public class Campus {
    @Id
    private String id;
    private String name;
    private String city;
    private String state;
    private double latitude;
    private double longitude;
    private int hostelStudentCount;
    private String dataSource = "SIMULATED_DEMO";

    public Campus() {}

    public Campus(String id, String name, String city, String state, double latitude, double longitude, int hostelStudentCount) {
        this.id = id;
        this.name = name;
        this.city = city;
        this.state = state;
        this.latitude = latitude;
        this.longitude = longitude;
        this.hostelStudentCount = hostelStudentCount;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }
    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
    public int getHostelStudentCount() { return hostelStudentCount; }
    public void setHostelStudentCount(int hostelStudentCount) { this.hostelStudentCount = hostelStudentCount; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
}
