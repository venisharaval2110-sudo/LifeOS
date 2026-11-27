package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class VaultSearchService {

    @Autowired private DocumentRepository docRepo;
    @Autowired private IdentityCardRepository cardRepo;
    @Autowired private SubscriptionRepository subRepo;
    @Autowired private PhysicalAssetRepository assetRepo;
    @Autowired private CredentialRepository credRepo;

    public static String getCleanFileName(String raw) {
        if (raw == null || raw.isBlank()) return "N/A";
        String clean = raw.trim();
        if (clean.endsWith(".locked")) {
            clean = clean.substring(0, clean.length() - ".locked".length());
        }
        if (clean.matches("^[a-fA-F0-9]{8}_.*")) {
            clean = clean.substring(9);
        } else if (clean.matches("^[a-fA-F0-9-]{36}_.*")) {
            clean = clean.substring(37);
        }
        int dotIdx = clean.lastIndexOf('.');
        if (dotIdx > 0) {
            clean = clean.substring(0, dotIdx);
        }
        return clean.replace('_', ' ').trim();
    }

    public String searchVault(Long userId, String query) {
        StringBuilder context = new StringBuilder();
        DateTimeFormatter dtf = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ENGLISH);
        
        List<Document> docs = docRepo.findByUserId(userId);
        if (docs != null) {
            docs.sort((a, b) -> {
                if (b.getUploadTime() != null && a.getUploadTime() != null) {
                    return b.getUploadTime().compareTo(a.getUploadTime());
                }
                return Long.compare(b.getId() != null ? b.getId() : 0, a.getId() != null ? a.getId() : 0);
            });
        } else {
            docs = new ArrayList<>();
        }

        Document latestBill = null;
        for (Document d : docs) {
            if ("BILL".equalsIgnoreCase(d.getCategory())) {
                latestBill = d;
                break;
            }
        }

        context.append("--- DOCUMENTS & BILLS ---\n");
        if (latestBill != null) {
            String cleanName = getCleanFileName(latestBill.getFileName());
            String timeStr = latestBill.getUploadTime() != null ? latestBill.getUploadTime().format(dtf) : "Recent";
            context.append("[MOST RECENT / LATEST ADDED BILL (LATEST)]:\n");
            context.append("- Bill Name: ").append(cleanName).append(" (File: ").append(latestBill.getFileName()).append(")\n");
            context.append("- Amount: ₹").append(latestBill.getAmount() != null ? latestBill.getAmount() : 0.0).append("\n");
            context.append("- Status: ").append(latestBill.getStatus() != null ? latestBill.getStatus() : "UNPAID").append("\n");
            context.append("- Added On: ").append(timeStr).append("\n\n");
        }

        double totalBills = 0.0;
        Set<String> uniqueDocs = new HashSet<>();
        boolean isFirstBill = true;
        for (Document d : docs) {
            String name = d.getFileName() != null ? d.getFileName() : "N/A";
            String clean = getCleanFileName(name);
            String cat = d.getCategory() != null ? d.getCategory() : "N/A";
            String amt = d.getAmount() != null ? String.valueOf(d.getAmount()) : "0.0";
            
            // deduplication key
            String key = name + "|" + cat + "|" + amt;
            if (!uniqueDocs.contains(key)) {
                uniqueDocs.add(key);
                String timeStr = d.getUploadTime() != null ? d.getUploadTime().format(dtf) : "N/A";
                context.append("- Name: ").append(clean)
                       .append(" (File: ").append(name).append(")")
                       .append(" | Category: ").append(cat)
                       .append(" | Added: ").append(timeStr);
                if ("BILL".equalsIgnoreCase(cat)) {
                    context.append(" | Amount: ₹").append(d.getAmount() != null ? d.getAmount() : 0.0)
                           .append(" | Status: ").append(d.getStatus() != null ? d.getStatus() : "N/A");
                    if (isFirstBill) {
                        context.append(" [LATEST BILL]");
                        isFirstBill = false;
                    }
                    if(d.getAmount() != null) totalBills += d.getAmount();
                }
                context.append("\n");
            }
        }
        context.append("[SYSTEM PRE-CALCULATED TOTAL OF ALL UNIQUE BILLS: ₹").append(totalBills).append("]\n\n");

        List<IdentityCard> cards = cardRepo.findByUserId(userId);
        if (cards != null) {
            cards.sort((a, b) -> Long.compare(b.getId() != null ? b.getId() : 0, a.getId() != null ? a.getId() : 0));
        } else {
            cards = new ArrayList<>();
        }

        IdentityCard latestLicence = null;
        for (IdentityCard c : cards) {
            String cn = c.getCardName() != null ? c.getCardName().toLowerCase() : "";
            if (cn.contains("licen") || cn.contains("dl") || cn.contains("driving")) {
                latestLicence = c;
                break;
            }
        }

        context.append("--- IDENTITY MATRIX ---\n");
        if (latestLicence != null) {
            context.append("[MOST RECENT / LATEST ADDED DRIVING LICENCE (LATEST)]:\n");
            context.append("- Document Type: ").append(latestLicence.getCardName()).append("\n");
            context.append("- Card Holder: ").append(latestLicence.getCardHolder() != null ? latestLicence.getCardHolder() : "N/A").append("\n");
            context.append("- Number: ").append(latestLicence.getCardNumber() != null ? latestLicence.getCardNumber() : "N/A").append("\n");
            context.append("- Expiry Date: ").append(latestLicence.getExpiryDate() != null ? latestLicence.getExpiryDate() : "N/A").append("\n\n");
        }
        if (!cards.isEmpty()) {
            IdentityCard newestCard = cards.get(0);
            context.append("[MOST RECENT / LATEST ADDED IDENTITY CARD OVERALL (LATEST)]:\n");
            context.append("- Document Type: ").append(newestCard.getCardName()).append("\n");
            context.append("- Card Holder: ").append(newestCard.getCardHolder() != null ? newestCard.getCardHolder() : "N/A").append("\n");
            context.append("- Number: ").append(newestCard.getCardNumber() != null ? newestCard.getCardNumber() : "N/A").append("\n");
            context.append("- Expiry Date: ").append(newestCard.getExpiryDate() != null ? newestCard.getExpiryDate() : "N/A").append("\n\n");
        }

        Set<String> uniqueCards = new HashSet<>();
        boolean isFirstCard = true;
        for (IdentityCard c : cards) {
            String cName = c.getCardName() != null ? c.getCardName() : "N/A";
            String cNum = c.getCardNumber() != null ? c.getCardNumber() : "N/A";
            String cKey = cName + "|" + cNum;
            if (!uniqueCards.contains(cKey)) {
                uniqueCards.add(cKey);
                context.append("- Type/Name: ").append(cName)
                       .append(" | Holder: ").append(c.getCardHolder() != null ? c.getCardHolder() : "N/A")
                       .append(" | ID Number: ").append(cNum)
                       .append(" | Expiry: ").append(c.getExpiryDate() != null ? c.getExpiryDate() : "N/A");
                if (isFirstCard) {
                    context.append(" [LATEST]");
                    isFirstCard = false;
                }
                context.append("\n");
            }
        }
        context.append("\n");

        List<Subscription> subs = subRepo.findByUserId(userId);
        context.append("--- SUBSCRIPTIONS ---\n");
        Set<String> uniqueSubs = new HashSet<>();
        for (Subscription s : subs) {
            String sName = s.getServiceName() != null ? s.getServiceName() : "N/A";
            String sCost = s.getCost() != null ? String.valueOf(s.getCost()) : "0.0";
            String sKey = sName + "|" + sCost;
            if (!uniqueSubs.contains(sKey)) {
                uniqueSubs.add(sKey);
                context.append("- Service: ").append(sName)
                       .append(" | Cost: ").append(s.getCost() != null ? s.getCost() : 0.0)
                       .append(" | Cycle: ").append(s.getCycle() != null ? s.getCycle() : "N/A").append("\n");
            }
        }
        context.append("\n");

        List<PhysicalAsset> assets = assetRepo.findByUserId(userId);
        context.append("--- PHYSICAL ASSETS ---\n");
        for (PhysicalAsset a : assets) {
            context.append("- Asset Name: ").append(a.getName() != null ? a.getName() : "N/A")
                   .append(" | Category: ").append(a.getCategory() != null ? a.getCategory() : "N/A")
                   .append(" | Serial No: ").append(a.getSerialNumber() != null ? a.getSerialNumber() : "N/A")
                   .append(" | Price: ").append(a.getPurchasePrice() != null ? a.getPurchasePrice() : 0.0).append("\n");
        }
        context.append("\n");

        List<Credential> creds = credRepo.findByUserId(userId);
        context.append("--- CREDENTIALS (PASSWORDS) ---\n");
        for (Credential c : creds) {
            context.append("- Title: ").append(c.getTitle() != null ? c.getTitle() : "N/A")
                   .append(" | Username: ").append(c.getUsername() != null ? c.getUsername() : "N/A")
                   .append(" | Secret/Password: ").append(c.getSecretValue() != null ? c.getSecretValue() : "N/A").append("\n");
        }

        return context.toString();
    }
}
