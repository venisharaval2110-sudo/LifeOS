package com.example.life.sms;

/**
 * Encapsulates the outcome of an SMS delivery operation.
 * Keeps status codes, message references, and failure reasons server-side
 * without exposing internal provider details or security tokens.
 */
public class SmsDeliveryResult {

    private final boolean delivered;
    private final String provider;
    private final String messageId;
    private final String statusMessage;

    public SmsDeliveryResult(boolean delivered, String provider, String messageId, String statusMessage) {
        this.delivered = delivered;
        this.provider = provider;
        this.messageId = messageId;
        this.statusMessage = statusMessage;
    }

    public static SmsDeliveryResult success(String provider, String messageId) {
        return new SmsDeliveryResult(true, provider, messageId, "Delivered successfully");
    }

    public static SmsDeliveryResult failure(String provider, String reason) {
        return new SmsDeliveryResult(false, provider, null, reason != null ? reason : "Delivery failed");
    }

    public static SmsDeliveryResult disabled(String reason) {
        return new SmsDeliveryResult(false, "disabled", null, reason != null ? reason : "SMS service is disabled");
    }

    public boolean isDelivered() {
        return delivered;
    }

    public String getProvider() {
        return provider;
    }

    public String getMessageId() {
        return messageId;
    }

    public String getStatusMessage() {
        return statusMessage;
    }

    @Override
    public String toString() {
        return "SmsDeliveryResult{" +
                "delivered=" + delivered +
                ", provider='" + provider + '\'' +
                ", messageId='" + messageId + '\'' +
                ", statusMessage='" + statusMessage + '\'' +
                '}';
    }
}
