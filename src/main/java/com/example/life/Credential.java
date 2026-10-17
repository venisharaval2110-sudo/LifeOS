package com.example.life;

import jakarta.persistence.*;

@Entity
public class Credential {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;       // e.g. "Home Wi-Fi"
    private String username;    // e.g. "admin" (Optional)
    
    @Convert(converter = AesGcmCryptoConverter.class)
    @Column(columnDefinition = "TEXT")
    private String secretValue; // Holds the encrypted Base64 String
    
    private String category;    // e.g. "WIFI", "API", "WALLET"

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getSecretValue() { return secretValue; }
    public void setSecretValue(String secretValue) { this.secretValue = secretValue; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
}