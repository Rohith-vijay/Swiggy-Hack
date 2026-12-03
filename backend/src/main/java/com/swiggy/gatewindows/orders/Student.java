package com.swiggy.gatewindows.orders;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "students")
public class Student {
    @Id
    private String id;
    private String name;
    private String hostelBlock;
    private String phoneMasked;
    private String defaultGateId;
    private String campusId;
    private String dataSource = "SIMULATED_DEMO";

    public Student() {}

    public Student(String id, String name, String hostelBlock, String phoneMasked, String defaultGateId, String campusId) {
        this.id = id;
        this.name = name;
        this.hostelBlock = hostelBlock;
        this.phoneMasked = phoneMasked;
        this.defaultGateId = defaultGateId;
        this.campusId = campusId;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getHostelBlock() { return hostelBlock; }
    public void setHostelBlock(String hostelBlock) { this.hostelBlock = hostelBlock; }
    public String getPhoneMasked() { return phoneMasked; }
    public void setPhoneMasked(String phoneMasked) { this.phoneMasked = phoneMasked; }
    public String getDefaultGateId() { return defaultGateId; }
    public void setDefaultGateId(String defaultGateId) { this.defaultGateId = defaultGateId; }
    public String getCampusId() { return campusId; }
    public void setCampusId(String campusId) { this.campusId = campusId; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
}
