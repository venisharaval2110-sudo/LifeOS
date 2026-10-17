package com.example.life;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Entity
public class Subscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String serviceName; // e.g. "Netflix", "Gym"
    private Double cost;        // e.g. 15.99
    private LocalDate nextBillingDate;
    private String cycle;       // "MONTHLY" or "YEARLY"
    private String icon;        // FontAwesome class e.g. "fa-brands fa-netflix"
    private String status = "active"; // active | paused | cancelled

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    // --- EXPIRY STATUS CALCULATOR LOGIC (3-Day Window) ---
    public String getExpiryStatus() {
        if (nextBillingDate == null) {
            return "NONE";
        }
        LocalDate today = LocalDate.now();
        if (nextBillingDate.isBefore(today)) {
            return "EXPIRED"; // Red Zone
        } else if (!nextBillingDate.isAfter(today.plusDays(3))) {
            return "WARNING"; // Yellow Zone
        } else {
            return "VALID"; // Green Zone
        }
    }

    public String getExpiryStatusColor() {
        switch (getExpiryStatus()) {
            case "EXPIRED": return "#ef4444";
            case "WARNING": return "#f59e0b";
            case "VALID":   return "#10b981";
            default:        return "#6b7280";
        }
    }

    // --- TIME AWARE LOGIC FOR PROGRESS BAR ---
    @Transient
    public long getDaysUntilDue() {
        if (nextBillingDate == null) return 0;
        long days = ChronoUnit.DAYS.between(LocalDate.now(), nextBillingDate);
        return days < 0 ? 0 : days; 
    }

    @Transient
    public int getProgressPercentage() {
        long days = getDaysUntilDue();
        int totalDays;
        switch(cycle != null ? cycle : "MONTHLY") {
            case "YEARLY": totalDays = 365; break;
            case "BIANNUALLY": totalDays = 180; break;
            case "QUARTERLY": totalDays = 90; break;
            default: totalDays = 30; break; 
        }
        int percent = (int) (((double) (totalDays - days) / totalDays) * 100);
        return Math.min(Math.max(percent, 0), 100);
    }

    // --- Getters and Setters ---
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getServiceName() { return serviceName; }
    public void setServiceName(String serviceName) { this.serviceName = serviceName; }
    public Double getCost() { return cost; }
    public void setCost(Double cost) { this.cost = cost; }
    public LocalDate getNextBillingDate() { return nextBillingDate; }
    public void setNextBillingDate(LocalDate nextBillingDate) { this.nextBillingDate = nextBillingDate; }
    public String getCycle() { return cycle; }
    public void setCycle(String cycle) { this.cycle = cycle; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
}
