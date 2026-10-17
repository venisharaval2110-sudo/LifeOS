package com.example.life;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Entity
public class PhysicalAsset {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;             // e.g. "MacBook Pro M3"
    private String category;         // e.g. "Electronics", "Vehicle"
    private String serialNumber;     // e.g. "IMEI...", "VIN..."
    private Double purchasePrice;    // e.g. 150000.0
    private LocalDate purchaseDate;
    private LocalDate warrantyExpiry;
    private String icon;             // FontAwesome class
    private Double currentValuation;
    private String status = "active"; // active | deleted

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    // --- EXPIRY STATUS CALCULATOR LOGIC (3-Day Window) ---
    public String getExpiryStatus() {
        if (warrantyExpiry == null) {
            return "NONE";
        }
        LocalDate today = LocalDate.now();
        if (warrantyExpiry.isBefore(today)) {
            return "EXPIRED"; // Red Zone
        } else if (!warrantyExpiry.isAfter(today.plusDays(3))) {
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

    // --- TIME AWARE LOGIC FOR WARRANTY ---
    @Transient
    public long getWarrantyDaysLeft() {
        if (warrantyExpiry == null) return 0;
        long days = ChronoUnit.DAYS.between(LocalDate.now(), warrantyExpiry);
        return days < 0 ? 0 : days;
    }

    @Transient
    public boolean isWarrantyActive() {
        return getWarrantyDaysLeft() > 0;
    }

    // --- Getters and Setters ---
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getSerialNumber() { return serialNumber; }
    public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }
    public Double getPurchasePrice() { return purchasePrice; }
    public void setPurchasePrice(Double purchasePrice) { this.purchasePrice = purchasePrice; }
    public LocalDate getPurchaseDate() { return purchaseDate; }
    public void setPurchaseDate(LocalDate purchaseDate) { this.purchaseDate = purchaseDate; }
    public LocalDate getWarrantyExpiry() { return warrantyExpiry; }
    public void setWarrantyExpiry(LocalDate warrantyExpiry) { this.warrantyExpiry = warrantyExpiry; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public Double getCurrentValuation() { return currentValuation; }
    public void setCurrentValuation(Double currentValuation) { this.currentValuation = currentValuation; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
}
