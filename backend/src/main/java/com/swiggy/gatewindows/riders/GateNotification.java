package com.swiggy.gatewindows.riders;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "gate_notifications")
public class GateNotification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String studentId;
    private String studentName;
    private String orderId;
    private String batchId;
    private String gateName;
    private String title;
    @Column(length = 600)
    private String message;
    private String type; // BATCH_FORMED, RIDER_DISPATCHED, ARRIVING_AT_GATE, DELIVERED, SPLIT_NOTICE
    private boolean readFlag = false;
    private boolean simulated = true;
    private Instant createdAt = Instant.now();

    public GateNotification() {}

    public GateNotification(String studentId, String studentName, String orderId, String batchId,
                            String gateName, String title, String message, String type) {
        this.studentId = studentId;
        this.studentName = studentName;
        this.orderId = orderId;
        this.batchId = batchId;
        this.gateName = gateName;
        this.title = title;
        this.message = message;
        this.type = type;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getStudentId() { return studentId; }
    public void setStudentId(String studentId) { this.studentId = studentId; }
    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }
    public String getGateName() { return gateName; }
    public void setGateName(String gateName) { this.gateName = gateName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public boolean isReadFlag() { return readFlag; }
    public void setReadFlag(boolean readFlag) { this.readFlag = readFlag; }
    public boolean isSimulated() { return simulated; }
    public void setSimulated(boolean simulated) { this.simulated = simulated; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
