package com.example.life;

import org.springframework.stereotype.Service;

@Service
public class BroadcastService {

    private String currentBroadcastMessage = "";

    public String getCurrentBroadcastMessage() {
        return currentBroadcastMessage;
    }

    public void setCurrentBroadcastMessage(String message) {
        this.currentBroadcastMessage = message != null ? message.trim() : "";
    }

    public void clearBroadcastMessage() {
        this.currentBroadcastMessage = "";
    }
}
