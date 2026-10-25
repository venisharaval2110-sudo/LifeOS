package com.example.life.sms;

import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * Standard Twilio SMS Gateway integration implementation.
 * Reads credentials strictly from environment / Spring properties without hardcoding.
 * Uses lightweight Java HttpClient with strict connect & request timeouts.
 */
@Service
public class TwilioSmsService implements SmsService {

    private static final Logger log = LoggerFactory.getLogger(TwilioSmsService.class);

    @Value("${lifeos.sms.enabled:false}")
    private boolean smsEnabled;

    @Value("${lifeos.sms.provider:twilio}")
    private String provider;

    @Value("${lifeos.sms.twilio.account-sid:}")
    private String accountSid;

    @Value("${lifeos.sms.twilio.auth-token:}")
    private String authToken;

    @Value("${lifeos.sms.twilio.from-phone:}")
    private String fromPhone;

    @Value("${lifeos.sms.default-country-code:+91}")
    private String defaultCountryCode;

    private final HttpClient httpClient;

    public TwilioSmsService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    // Constructor for testing / dependency injection
    public TwilioSmsService(boolean smsEnabled, String accountSid, String authToken, String fromPhone, String defaultCountryCode) {
        this.smsEnabled = smsEnabled;
        this.provider = "twilio";
        this.accountSid = accountSid;
        this.authToken = authToken;
        this.fromPhone = fromPhone;
        this.defaultCountryCode = defaultCountryCode;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Override
    public boolean isConfigured() {
        return smsEnabled
                && accountSid != null && !accountSid.isBlank()
                && authToken != null && !authToken.isBlank()
                && fromPhone != null && !fromPhone.isBlank();
    }

    @Override
    public SmsDeliveryResult sendSms(String toPhoneNumber, String messageText) {
        if (!smsEnabled) {
            log.info("[SMS-SERVICE] SMS delivery skipped: lifeos.sms.enabled is false.");
            return SmsDeliveryResult.disabled("SMS gateway disabled in configuration (lifeos.sms.enabled=false)");
        }

        if (!isConfigured()) {
            log.warn("[SMS-SERVICE] Twilio SMS gateway is enabled but required configuration is incomplete: " +
                    "accountSid present: {}, authToken present: {}, fromPhone present: {}. SMS dispatch skipped.",
                    (accountSid != null && !accountSid.isBlank()),
                    (authToken != null && !authToken.isBlank()),
                    (fromPhone != null && !fromPhone.isBlank()));
            return SmsDeliveryResult.failure("twilio", "SMS provider credentials not configured");
        }

        if (toPhoneNumber == null || toPhoneNumber.trim().isEmpty()) {
            return SmsDeliveryResult.failure("twilio", "Recipient phone number is empty");
        }

        String formattedDestination = formatE164(toPhoneNumber.trim(), defaultCountryCode);
        String formattedFrom = formatE164(fromPhone.trim(), defaultCountryCode);

        try {
            String twilioEndpoint = String.format("https://api.twilio.com/2010-04-01/Accounts/%s/Messages.json", accountSid.trim());
            String authHeader = "Basic " + Base64.getEncoder().encodeToString(
                    (accountSid.trim() + ":" + authToken.trim()).getBytes(StandardCharsets.UTF_8));

            String formBody = "To=" + URLEncoder.encode(formattedDestination, StandardCharsets.UTF_8)
                    + "&From=" + URLEncoder.encode(formattedFrom, StandardCharsets.UTF_8)
                    + "&Body=" + URLEncoder.encode(messageText, StandardCharsets.UTF_8);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(twilioEndpoint))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", authHeader)
                    .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(formBody, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            int statusCode = response.statusCode();
            String responseBody = response.body();

            if (statusCode >= 200 && statusCode < 300) {
                String sid = "UNKNOWN";
                try {
                    JSONObject json = new JSONObject(responseBody);
                    if (json.has("sid")) {
                        sid = json.getString("sid");
                    }
                } catch (Exception ignored) {
                }

                log.info("[SMS-SERVICE] Twilio SMS dispatched successfully to {} [Message SID: {}]",
                        maskPhone(formattedDestination), sid);
                return SmsDeliveryResult.success("twilio", sid);
            } else {
                String errorReason = "HTTP " + statusCode;
                try {
                    JSONObject json = new JSONObject(responseBody);
                    if (json.has("message")) {
                        errorReason = json.getString("message");
                    }
                } catch (Exception ignored) {
                }

                log.warn("[SMS-SERVICE] Twilio SMS dispatch rejected by provider [HTTP {}]: {}", statusCode, errorReason);
                return SmsDeliveryResult.failure("twilio", "Provider rejected dispatch: " + errorReason);
            }

        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            log.error("[SMS-SERVICE] Twilio SMS dispatch interrupted: {}", ie.getMessage());
            return SmsDeliveryResult.failure("twilio", "SMS dispatch interrupted");
        } catch (Exception ex) {
            log.error("[SMS-SERVICE] Twilio SMS dispatch network/gateway error: {}", ex.getMessage());
            return SmsDeliveryResult.failure("twilio", "Gateway transmission error: " + ex.getMessage());
        }
    }

    /**
     * Formats destination number to E.164 standard (+[country code][number]).
     */
    public static String formatE164(String rawPhone, String defaultPrefix) {
        if (rawPhone == null) return "";
        String cleaned = rawPhone.replaceAll("[^0-9+]", "");
        if (cleaned.startsWith("+")) {
            return cleaned;
        }
        if (cleaned.startsWith("0")) {
            cleaned = cleaned.substring(1);
        }
        String prefix = (defaultPrefix != null && defaultPrefix.startsWith("+")) ? defaultPrefix : "+91";
        if (cleaned.length() == 10) {
            return prefix + cleaned;
        }
        if (cleaned.startsWith("91") && cleaned.length() == 12) {
            return "+" + cleaned;
        }
        return prefix + cleaned;
    }

    /**
     * Safely masks destination phone for server logs to prevent PII exposure.
     * Example: +919898440985 -> +91 ******0985
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 6) {
            return "+91 ******XXXX";
        }
        int len = phone.length();
        String prefix = phone.substring(0, Math.min(3, len));
        String suffix = phone.substring(Math.max(0, len - 4));
        return prefix + " ******" + suffix;
    }
}
