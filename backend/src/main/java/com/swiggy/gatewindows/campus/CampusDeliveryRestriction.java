package com.swiggy.gatewindows.campus;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "campus_delivery_restrictions")
public class CampusDeliveryRestriction {
    @Id
    private String id;
    private String campusId;
    private String gateId;
    private String restrictionType;
    private String curfewStartTime;
    private String curfewEndTime;
    private String description;

    public CampusDeliveryRestriction() {}

    public CampusDeliveryRestriction(String id, String campusId, String gateId, String restrictionType, String curfewStartTime, String curfewEndTime, String description) {
        this.id = id;
        this.campusId = campusId;
        this.gateId = gateId;
        this.restrictionType = restrictionType;
        this.curfewStartTime = curfewStartTime;
        this.curfewEndTime = curfewEndTime;
        this.description = description;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getCampusId() { return campusId; }
    public void setCampusId(String campusId) { this.campusId = campusId; }
    public String getGateId() { return gateId; }
    public void setGateId(String gateId) { this.gateId = gateId; }
    public String getRestrictionType() { return restrictionType; }
    public void setRestrictionType(String restrictionType) { this.restrictionType = restrictionType; }
    public String getCurfewStartTime() { return curfewStartTime; }
    public void setCurfewStartTime(String curfewStartTime) { this.curfewStartTime = curfewStartTime; }
    public String getCurfewEndTime() { return curfewEndTime; }
    public void setCurfewEndTime(String curfewEndTime) { this.curfewEndTime = curfewEndTime; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
