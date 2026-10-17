package com.example.life;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
public class IdentityCard {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String cardName;        // e.g. "Passport"
    private String cardHolder;     // e.g. "John Doe"
    private String cardNumber;     // e.g. "A1234567"
    private String expiryDate;     // e.g. "2030-12-31"
    private String colorTheme;     // e.g. "blue", "gold", "black"

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    // --- EXPIRY STATUS CALCULATOR LOGIC (3-Day Window) ---
    public String getExpiryStatus() {
        if (expiryDate == null || expiryDate.isEmpty()) {
            return "NONE";
        }
        try {
            LocalDate exp = LocalDate.parse(expiryDate);
            LocalDate today = LocalDate.now();
            if (exp.isBefore(today)) {
                return "EXPIRED"; // Red Zone
            } else if (!exp.isAfter(today.plusDays(3))) {
                return "WARNING"; // Yellow Zone (Expiring today, tomorrow, or within 3 days)
            } else {
                return "VALID"; // Green Zone
            }
        } catch (Exception e) {
            return "NONE";
        }
    }

    public String getExpiryStatusColor() {
        switch (getExpiryStatus()) {
            case "EXPIRED": return "#ef4444"; // Red
            case "WARNING": return "#f59e0b"; // Yellow / Orange
            case "VALID":   return "#10b981"; // Green
            default:        return "#6b7280"; // Muted Gray
        }
    }

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCardName() { return cardName; }
    public void setCardName(String cardName) { this.cardName = cardName; }
    public String getCardHolder() { return cardHolder; }
    public void setCardHolder(String cardHolder) { this.cardHolder = cardHolder; }
    public String getCardNumber() { return cardNumber; }
    public void setCardNumber(String cardNumber) { this.cardNumber = cardNumber; }
    public String getExpiryDate() { return expiryDate; }
    public void setExpiryDate(String expiryDate) { this.expiryDate = expiryDate; }
    public String getColorTheme() { return colorTheme; }
    public void setColorTheme(String colorTheme) { this.colorTheme = colorTheme; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
}