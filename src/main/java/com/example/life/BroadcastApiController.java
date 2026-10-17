package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Collections;
import java.util.Map;

@RestController
public class BroadcastApiController {

    @Autowired
    private BroadcastService broadcastService;

    @GetMapping("/api/admin/broadcast/current")
    public Map<String, String> getCurrentBroadcast() {
        String msg = broadcastService.getCurrentBroadcastMessage();
        if (msg == null || msg.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        return Collections.singletonMap("message", msg);
    }
}
