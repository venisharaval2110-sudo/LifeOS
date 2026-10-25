package com.example.life.sms;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class TwilioSmsServiceTest {

    @Test
    @DisplayName("TwilioSmsService formats phone number to standard E.164 format")
    public void testPhoneFormatting() {
        assertEquals("+919898440985", TwilioSmsService.formatE164("9898440985", "+91"));
        assertEquals("+919898440985", TwilioSmsService.formatE164("+91 98984-40985", "+91"));
        assertEquals("+919898440985", TwilioSmsService.formatE164("09898440985", "+91"));
        assertEquals("+14155552671", TwilioSmsService.formatE164("+14155552671", "+91"));
    }

    @Test
    @DisplayName("TwilioSmsService safely masks phone number for telemetry and logs")
    public void testPhoneMasking() {
        assertEquals("+91 ******0985", TwilioSmsService.maskPhone("+919898440985"));
        assertEquals("+14 ******2671", TwilioSmsService.maskPhone("+14155552671"));
        assertEquals("+91 ******XXXX", TwilioSmsService.maskPhone(null));
        assertEquals("+91 ******XXXX", TwilioSmsService.maskPhone("123"));
    }

    @Test
    @DisplayName("Disabled SMS gateway returns disabled result cleanly without throwing")
    public void testDisabledGateway() {
        TwilioSmsService service = new TwilioSmsService(false, "ACxxx", "auth_token", "+15005550006", "+91");
        assertFalse(service.isConfigured());

        SmsDeliveryResult result = service.sendSms("9898440985", "Test code: 123456");
        assertNotNull(result);
        assertFalse(result.isDelivered());
        assertEquals("disabled", result.getProvider());
    }

    @Test
    @DisplayName("Enabled gateway with missing credentials reports failure gracefully")
    public void testEnabledWithMissingCredentials() {
        TwilioSmsService service = new TwilioSmsService(true, "", "", "", "+91");
        assertFalse(service.isConfigured());

        SmsDeliveryResult result = service.sendSms("9898440985", "Test code: 123456");
        assertNotNull(result);
        assertFalse(result.isDelivered());
        assertEquals("twilio", result.getProvider());
        assertTrue(result.getStatusMessage().contains("credentials not configured"));
    }
}
