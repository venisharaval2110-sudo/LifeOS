package com.example.life;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.Map;

@Controller
public class CustomErrorController implements ErrorController {

    @RequestMapping("/error")
    public Object handleError(HttpServletRequest request, HttpServletResponse response, HttpSession session) {
        Object statusObj = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int statusCode = HttpStatus.INTERNAL_SERVER_ERROR.value();
        if (statusObj != null) {
            try {
                statusCode = Integer.parseInt(statusObj.toString());
            } catch (Exception ignored) {}
        }

        String requestUri = (String) request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        String acceptHeader = request.getHeader("Accept");

        // If it's an API or AJAX request, return a clean JSON response instead of a Whitelabel HTML error
        if ((requestUri != null && requestUri.startsWith("/api/")) ||
            (acceptHeader != null && acceptHeader.contains("application/json")) ||
            "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))) {
            return ResponseEntity.status(statusCode).body(Map.of(
                "success", false,
                "status", statusCode,
                "message", "An unexpected error occurred or the requested endpoint was not found."
            ));
        }

        // For browser page requests, redirect gracefully so Whitelabel Error Page is NEVER displayed
        if (session != null && session.getAttribute("loggedInUser") != null) {
            return "redirect:/dashboard";
        }
        return "redirect:/";
    }
}
