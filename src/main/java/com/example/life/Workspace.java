package com.example.life; // Update to your package name

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "workspaces")
public class Workspace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String workspaceName;

    @Column(nullable = false, updatable = false)
    private String inviteCode; // Secure code to let employees join

    @OneToMany(mappedBy = "workspace", cascade = CascadeType.ALL)
    private List<User> members = new ArrayList<>();

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        // Generate a random 8-character invite code automatically
        this.inviteCode = java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    // --- Getters and Setters ---
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getWorkspaceName() { return workspaceName; }
    public void setWorkspaceName(String workspaceName) { this.workspaceName = workspaceName; }
    public String getInviteCode() { return inviteCode; }
    public List<User> getMembers() { return members; }
    public void setMembers(List<User> members) { this.members = members; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}