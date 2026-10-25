package com.example.life.sms;

/**
 * Modular SMS delivery abstraction for LifeOS.
 * Decouples controller logic from external telecom providers (Twilio, AWS SNS, etc.)
 * and ensures credential safety, formatted destination handling, and graceful fallback.
 */
public interface SmsService {

    /**
     * Sends an SMS message to the recipient's phone number.
     *
     * @param toPhoneNumber Destination phone number (standard format, e.g. +919898440985 or digits only)
     * @param messageText   Plaintext message content
     * @return SmsDeliveryResult with delivery status and provider info
     */
    SmsDeliveryResult sendSms(String toPhoneNumber, String messageText);

    /**
     * Checks if the SMS provider is configured and enabled in application settings.
     *
     * @return true if enabled and active credentials exist
     */
    boolean isConfigured();
}
