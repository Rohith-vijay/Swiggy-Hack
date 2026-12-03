package com.swiggy.gatewindows.riders;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "delivery_status_logs")
public class DeliveryStatusLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String orderId;
    private String status;
    private String message;
    private String source = "SIMULATED_DISPATCH";
    private Instant loggedAt = Instant.now();

    public DeliveryStatusLog() {}

    public DeliveryStatusLog(String orderId, String status, String message, String source) {
        this.orderId = orderId;
        this.status = status;
        this.message = message;
        this.source = source;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Instant getLoggedAt() { return loggedAt; }
    public void setLoggedAt(Instant loggedAt) { this.loggedAt = loggedAt; }
}
