package com.example.life;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "security_logs")
public class SecurityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String event;       // e.g., "Vault Unlocked", "Failed Login"
    private String logType;     // "SUCCESS" (Green), "ALERT" (Red), "INFO" (Blue)
    private LocalDateTime timestamp;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    // Constructor for easy logging
    public SecurityLog() {}

    public SecurityLog(String event, String logType, User user) {
        this.event = event;
        this.logType = logType;
        this.user = user;
        this.timestamp = LocalDateTime.now();
    }

    // Getters
    public Long getId() { return id; }
    public String getEvent() { return event; }
    public String getLogType() { return logType; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public User getUser() { return user; }

    // Setters
    public void setId(Long id) { this.id = id; }
    public void setEvent(String event) { this.event = event; }
    public void setLogType(String logType) { this.logType = logType; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }
    public void setUser(User user) { this.user = user; }
}