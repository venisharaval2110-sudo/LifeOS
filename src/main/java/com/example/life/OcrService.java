package com.example.life;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.*;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;

@Service
public class OcrService {
    
    private final String API_KEY = "K89080384588957"; 
    private final String API_URL = "https://api.ocr.space/parse/image";

    @Value("${openai.api.key:}")
    private String openAiApiKey;

    @Value("${openai.api.url:https://generativelanguage.googleapis.com/v1beta/openai}")
    private String openAiApiUrl;

    @Value("${openai.model:gemini-3.5-flash-lite}")
    private String openAiModel;

    public Double extractAmountFromImage(MultipartFile file) {
        if (file == null || file.isEmpty()) return 0.0;

        // 1. Primary High-Precision AI Vision Extraction
        if (openAiApiKey != null && !openAiApiKey.trim().isEmpty()) {
            try {
                Double aiAmount = extractAmountWithAiVision(file);
                if (aiAmount != null && aiAmount > 0.0) {
                    System.out.println("[SMART OCR] AI Vision successfully identified exact bill amount: ₹" + aiAmount);
                    return aiAmount;
                }
            } catch (Exception e) {
                System.out.println("[SMART OCR] AI Vision fallback to OCR Space: " + e.getMessage());
            }
        }

        // 2. Fallback to Cloud OCR + Robust Rule Engine
        System.out.println("[OCR ENGINE] Intercepted document. Checking file size...");
        try {
            byte[] imageBytes = compressImageDynamically(file);
            RestTemplate restTemplate = new RestTemplate();
            String base64Image = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(imageBytes);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            MultiValueMap<String, String> map = new LinkedMultiValueMap<>();
            map.add("apikey", API_KEY);
            map.add("base64Image", base64Image);
            map.add("OCREngine", "2"); 
            map.add("scale", "true"); 
            map.add("isTable", "true"); 

            HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(map, headers);
            ResponseEntity<String> response = restTemplate.postForEntity(API_URL, request, String.class);
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            
            if (root.has("IsErroredOnProcessing") && root.get("IsErroredOnProcessing").asBoolean()) {
                System.out.println("[OCR API ERROR] Cloud Engine Rejected File: " + root.path("ErrorMessage").toString());
                return 0.0;
            }
            
            JsonNode parsedResults = root.path("ParsedResults");
            if (parsedResults.isArray() && parsedResults.size() > 0) {
                String parsedText = parsedResults.get(0).path("ParsedText").asText();
                System.out.println("[OCR ENGINE] Text extraction successful. Routing to Robust Rule Engine...");
                return extractAmountRobust(parsedText);
            }
        } catch (Exception e) {
            System.out.println("[ERROR] OCR Engine failed: " + e.getMessage());
        }
        return 0.0; 
    }

    public Double extractAmountWithAiVision(MultipartFile file) throws Exception {
        if (openAiApiKey == null || openAiApiKey.trim().isEmpty()) {
            return null;
        }

        byte[] fileBytes = file.getBytes();
        if (fileBytes == null || fileBytes.length == 0) return null;

        String base64Image = Base64.getEncoder().encodeToString(fileBytes);
        String contentType = file.getContentType();
        String mimeType = (contentType != null && !contentType.isEmpty()) ? contentType : "image/jpeg";
        if (mimeType.toLowerCase().contains("pdf")) {
            mimeType = "application/pdf";
        }

        RestTemplate restTemplate = new RestTemplate();

        // 1. Google Gemini native Multimodal API
        if ((openAiApiUrl != null && openAiApiUrl.contains("googleapis.com")) || openAiApiKey.startsWith("AQ.")) {
            String geminiModel = (openAiModel != null && !openAiModel.trim().isEmpty()) ? openAiModel.trim() : "gemini-3.5-flash-lite";
            String geminiUrl = "https://generativelanguage.googleapis.com/v1beta/models/" + geminiModel + ":generateContent?key=" + openAiApiKey;

            Map<String, Object> textPart = Map.of(
                "text", "You are an expert document OCR and financial parser. Look at this utility bill, electricity bill, gas bill, or invoice image carefully. " +
                        "Identify the final net total bill amount payable by the consumer (look for 'Net Bill Amount', 'Total Amount Due', 'Amount Payable', 'Net Payable', 'Grand Total', or circled/highlighted payment total). " +
                        "Return ONLY the numeric value as a clean decimal number (e.g. 269.53). Do not output currency symbols, words, units, or explanations. If multiple amounts exist, return the final net payable amount."
            );
            Map<String, Object> inlineData = Map.of(
                "inline_data", Map.of(
                    "mime_type", mimeType,
                    "data", base64Image
                )
            );
            Map<String, Object> reqBody = Map.of(
                "contents", List.of(
                    Map.of("parts", List.of(textPart, inlineData))
                )
            );

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            ResponseEntity<Map> response = restTemplate.postForEntity(geminiUrl, new HttpEntity<>(reqBody, headers), Map.class);
            if (response.getBody() != null) {
                List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.getBody().get("candidates");
                if (candidates != null && !candidates.isEmpty()) {
                    Map<String, Object> content = (Map<String, Object>) candidates.get(0).get("content");
                    if (content != null) {
                        List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
                        if (parts != null && !parts.isEmpty()) {
                            String rawText = (String) parts.get(0).get("text");
                            Double parsed = parseAmountString(rawText);
                            if (parsed != null && parsed > 0.0) return parsed;
                        }
                    }
                }
            }
        } else {
            // 2. OpenAI chat/completions compatible vision API
            String completionsUrl = openAiApiUrl.endsWith("/") ? openAiApiUrl + "chat/completions" : openAiApiUrl + "/chat/completions";
            String dataUrl = "data:" + mimeType + ";base64," + base64Image;

            Map<String, Object> messageContent1 = Map.of("type", "text", "text", "Extract the final net bill amount payable from this bill image. Return ONLY the numeric value as a decimal (e.g. 269.53). No words or symbols.");
            Map<String, Object> messageContent2 = Map.of("type", "image_url", "image_url", Map.of("url", dataUrl));

            Map<String, Object> body = new HashMap<>();
            body.put("model", (openAiModel != null && !openAiModel.trim().isEmpty()) ? openAiModel.trim() : "gpt-4o");
            body.put("messages", List.of(
                Map.of("role", "user", "content", List.of(messageContent1, messageContent2))
            ));
            body.put("max_tokens", 100);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(openAiApiKey);

            ResponseEntity<Map> response = restTemplate.postForEntity(completionsUrl, new HttpEntity<>(body, headers), Map.class);
            if (response.getBody() != null) {
                List<Map<String, Object>> choices = (List<Map<String, Object>>) response.getBody().get("choices");
                if (choices != null && !choices.isEmpty()) {
                    Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
                    if (message != null) {
                        String rawContent = (String) message.get("content");
                        Double parsed = parseAmountString(rawContent);
                        if (parsed != null && parsed > 0.0) return parsed;
                    }
                }
            }
        }
        return null;
    }

    private Double parseAmountString(String raw) {
        if (raw == null) return null;
        String cleaned = raw.replace(",", "").trim();
        Matcher m = Pattern.compile("([0-9]+(?:\\.[0-9]{1,2})?)").matcher(cleaned);
        if (m.find()) {
            try {
                return Double.parseDouble(m.group(1));
            } catch (Exception ignored) {}
        }
        return null;
    }

    private byte[] compressImageDynamically(MultipartFile file) throws Exception {
        byte[] currentBytes = file.getBytes();
        long sizeInKB = currentBytes.length / 1024;
        if (sizeInKB <= 1000) return currentBytes;
        BufferedImage originalImage = ImageIO.read(new ByteArrayInputStream(currentBytes));
        if (originalImage == null) return currentBytes;
        double scaleFactor = 0.85; 
        while ((currentBytes.length / 1024) > 1000) {
            int newWidth = (int) (originalImage.getWidth() * scaleFactor);
            int newHeight = (int) (originalImage.getHeight() * scaleFactor);
            BufferedImage resizedImage = new BufferedImage(newWidth, newHeight, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = resizedImage.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(originalImage, 0, 0, newWidth, newHeight, null);
            g.dispose();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(resizedImage, "jpg", baos);
            currentBytes = baos.toByteArray();
            scaleFactor -= 0.15; 
            if (scaleFactor <= 0.1) break; 
        }
        return currentBytes;
    }

    private Double extractAmountRobust(String text) {
        text = text.replaceAll("\\b\\d{1,4}[/-]\\d{1,2}[/-]\\d{1,4}\\b", ""); 
        text = text.replaceAll("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b", ""); 
        text = text.replaceAll("\\b\\d{10}\\b", ""); 
        
        String[] lines = text.split("\\r?\\n");
        Map<Double, Integer> scoreMap = new HashMap<>();
        Set<Double> blacklistedAmounts = new HashSet<>();
        
        Pattern pattern = Pattern.compile("(?:rs\\.?|inr|₹|\\$)?\\s*([0-9]{1,3}(?:,[0-9]{2,3})*|[0-9]+)(?:\\.([0-9]{1,2}))?\\b(?:\\s*/-)?", Pattern.CASE_INSENSITIVE);
        
        String[] ultimateKeywords = {"net bill amount", "total amount", "net payable", "amount due", "due amount", "amount payable", "payable amount", "grand total", "total due", "net amount", "please pay", "current charges", "bill amount", "total invoice", "total involce", "invoice amount", "total bill"};
        
        for (String line : lines) {
            String lowerLine = line.toLowerCase();
            if (lowerLine.contains("cash") || lowerLine.contains("tender") || lowerLine.contains("change") || lowerLine.contains("paid") || lowerLine.contains("payment") || lowerLine.contains("arrears") || lowerLine.contains("previous")) {
                Matcher matcher = pattern.matcher(lowerLine);
                while (matcher.find()) {
                    try {
                        String integerPart = matcher.group(1).replace(",", "");
                        String decimalPart = matcher.group(2);
                        double amt = Double.parseDouble(integerPart + (decimalPart != null ? "." + decimalPart : ""));
                        blacklistedAmounts.add(amt);
                    } catch (Exception e) {}
                }
            }
        }

        boolean recentUltimateKeyword = false;
        boolean recentMinorKeyword = false;
        double maxValidAmount = 0.0;

        for (String line : lines) {
            String lowerLine = line.toLowerCase().trim();
            
            // Strip leading table row serial numbers (e.g. "1. ", "16 ", "23 ")
            String sanitizedLine = lowerLine.replaceFirst("^\\s*\\d{1,2}\\s*[:.)|-]\\s*", "")
                                            .replaceFirst("^\\s*\\d{1,2}\\s+(?=[a-z])", "");
            // Strip formula expressions like "(10 ± 11)" or "(16-17)" or "(12 ± 13-14-15)"
            sanitizedLine = sanitizedLine.replaceAll("\\([0-9\\s±+\\-\\*/]+\\)", "");
            
            if (sanitizedLine.contains("previous") || sanitizedLine.contains("arrears") || sanitizedLine.contains("account no") || sanitizedLine.contains("meter no") || sanitizedLine.contains("customer no")) {
                continue; 
            }

            boolean foundUltimateKeyword = false;
            for (String keyword : ultimateKeywords) {
                if (sanitizedLine.contains(keyword)) {
                    foundUltimateKeyword = true;
                    break;
                }
            }
            if (foundUltimateKeyword) recentUltimateKeyword = true;
            
            boolean foundMinorKeyword = false;
            if (!foundUltimateKeyword && (sanitizedLine.contains("total") || sanitizedLine.contains("payable") || sanitizedLine.contains("due"))) {
                foundMinorKeyword = true;
                recentMinorKeyword = true;
            }

            Matcher matcher = pattern.matcher(sanitizedLine);
            boolean foundNumberOnLine = false;

            while (matcher.find()) {
                foundNumberOnLine = true;
                try {
                    String rawMatch = matcher.group(0).toLowerCase();
                    String integerPart = matcher.group(1).replace(",", "");
                    String decimalPart = matcher.group(2);
                    
                    double amount = Double.parseDouble(integerPart + (decimalPart != null ? "." + decimalPart : ""));
                    
                    boolean hasDecimal = decimalPart != null;
                    boolean hasComma = rawMatch.contains(",");
                    boolean hasCurrency = rawMatch.contains("rs") || rawMatch.contains("inr") || rawMatch.contains("₹") || rawMatch.contains("/-") || rawMatch.contains("$");
                    
                    if (amount >= 10000 && !hasDecimal && !hasComma && !hasCurrency) continue; 
                    if (amount < 1.0 || amount > 500000.0) continue; 
                    if (blacklistedAmounts.contains(amount)) continue; 
                    
                    int score = 0;
                    if (rawMatch.contains("/-")) score += 20; 
                    if (hasCurrency) score += 50;
                    if (hasDecimal) score += 30;
                    
                    if (recentUltimateKeyword || foundUltimateKeyword) {
                        score += 500;
                    } else if (recentMinorKeyword || foundMinorKeyword) {
                        score += 50;
                    }

                    // Penalize standalone small integers (< 50) without decimals/currency so row numbers don't win
                    if (amount < 50.0 && !hasDecimal && !hasCurrency) {
                        score -= 200;
                    }

                    if (hasDecimal || hasCurrency || hasComma) {
                         if (amount > maxValidAmount) maxValidAmount = amount;
                    }

                    scoreMap.put(amount, scoreMap.getOrDefault(amount, 0) + score);
                } catch (Exception e) {}
            }

            // Fix the leak: if ANY number was found on this line (even blacklisted), consume the keyword flag!
            if (foundNumberOnLine) {
                recentUltimateKeyword = false;
                recentMinorKeyword = false;
            }
        }
        
        double bestAmount = 0.0;
        int maxScore = -1;
        for (Map.Entry<Double, Integer> entry : scoreMap.entrySet()) {
            if (entry.getValue() > maxScore) {
                maxScore = entry.getValue();
                bestAmount = entry.getKey();
            } else if (entry.getValue() == maxScore && entry.getKey() > bestAmount) {
                bestAmount = entry.getKey();
            }
        }
        
        if (maxScore <= 0 && maxValidAmount > 0) return maxValidAmount;
        if (bestAmount == 0.0) return maxValidAmount;
        
        return bestAmount;
    }
}