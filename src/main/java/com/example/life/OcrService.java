package com.example.life;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

@Service
public class OcrService {
    
    private final String API_KEY = "K89080384588957"; 
    private final String API_URL = "https://api.ocr.space/parse/image";

    public Double extractAmountFromImage(MultipartFile file) {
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
        
        Pattern pattern = Pattern.compile("\\b(?:rs\\.?|inr|\\$)?\\s*([0-9]{1,3}(?:,[0-9]{2,3})*|[0-9]+)(?:\\.([0-9]{1,2}))?\\b(?:\\s*/-)?", Pattern.CASE_INSENSITIVE);
        
        String[] ultimateKeywords = {"total amount", "net payable", "amount due", "due amount", "amount payable", "payable amount", "grand total", "total due", "net amount", "please pay", "current charges", "bill amount", "total involce", "invoice amount", "total bill"};
        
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
            String lowerLine = line.toLowerCase();
            
            if (lowerLine.contains("previous") || lowerLine.contains("arrears") || lowerLine.contains("account no") || lowerLine.contains("meter no") || lowerLine.contains("customer no")) {
                continue; 
            }

            boolean foundUltimateKeyword = false;
            for (String keyword : ultimateKeywords) {
                if (lowerLine.contains(keyword)) {
                    foundUltimateKeyword = true;
                    break;
                }
            }
            if (foundUltimateKeyword) recentUltimateKeyword = true;
            
            boolean foundMinorKeyword = false;
            if (!foundUltimateKeyword && (lowerLine.contains("total") || lowerLine.contains("payable") || lowerLine.contains("due"))) {
                foundMinorKeyword = true;
                recentMinorKeyword = true;
            }

            Matcher matcher = pattern.matcher(lowerLine);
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
                    boolean hasCurrency = rawMatch.contains("rs") || rawMatch.contains("inr") || rawMatch.contains("/-") || rawMatch.contains("$");
                    
                    if (amount >= 10000 && !hasDecimal && !hasComma && !hasCurrency) continue; 
                    if (amount < 1.0 || amount > 500000.0) continue; 
                    if (blacklistedAmounts.contains(amount)) continue; 
                    
                    int score = 0;
                    if (rawMatch.contains("/-")) score += 20; 
                    if (hasCurrency) score += 10;
                    
                    if (recentUltimateKeyword) {
                        score += 500;
                    } else if (recentMinorKeyword) {
                        score += 30;
                    } else if (foundUltimateKeyword) {
                         score += 500;
                    } else if (foundMinorKeyword) {
                         score += 30;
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