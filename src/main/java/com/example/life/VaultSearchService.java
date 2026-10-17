package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class VaultSearchService {

    @Autowired private DocumentRepository docRepo;
    @Autowired private IdentityCardRepository cardRepo;
    @Autowired private SubscriptionRepository subRepo;
    @Autowired private PhysicalAssetRepository assetRepo;
    @Autowired private CredentialRepository credRepo;
    
    

    public String searchVault(Long userId, String query) {
        StringBuilder context = new StringBuilder();
        
        List<Document> docs = docRepo.findByUserId(userId);
        context.append("--- DOCUMENTS & BILLS ---\n");
        double totalBills = 0.0;
        Set<String> uniqueDocs = new HashSet<>();
        for (Document d : docs) {
            String name = d.getFileName() != null ? d.getFileName() : "N/A";
            String cat = d.getCategory() != null ? d.getCategory() : "N/A";
            String amt = d.getAmount() != null ? String.valueOf(d.getAmount()) : "0.0";
            
            // deduplication key
            String key = name + "|" + cat + "|" + amt;
            if (!uniqueDocs.contains(key)) {
                uniqueDocs.add(key);
                context.append("- Name: ").append(name)
                       .append(" | Category: ").append(cat);
                if ("BILL".equalsIgnoreCase(cat)) {
                    context.append(" | Amount: ").append(d.getAmount() != null ? d.getAmount() : 0.0)
                           .append(" | Status: ").append(d.getStatus() != null ? d.getStatus() : "N/A");
                    if(d.getAmount() != null) totalBills += d.getAmount();
                }
                context.append("\n");
            }
        }
        context.append("[SYSTEM PRE-CALCULATED TOTAL OF ALL UNIQUE BILLS: ").append(totalBills).append("]\n\n");

        List<IdentityCard> cards = cardRepo.findByUserId(userId);
        context.append("--- IDENTITY MATRIX ---\n");
        Set<String> uniqueCards = new HashSet<>();
        for (IdentityCard c : cards) {
            String cName = c.getCardName() != null ? c.getCardName() : "N/A";
            String cNum = c.getCardNumber() != null ? c.getCardNumber() : "N/A";
            String cKey = cName + "|" + cNum;
            if (!uniqueCards.contains(cKey)) {
                uniqueCards.add(cKey);
                context.append("- Type/Name: ").append(cName)
                       .append(" | Holder: ").append(c.getCardHolder() != null ? c.getCardHolder() : "N/A")
                       .append(" | ID Number: ").append(cNum).append("\n");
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

        String systemPrompt = "You are Nexus Vault AI, an intelligent data retrieval assistant.\n" +
            "You have full access to the user's secure databanks across 5 categories: Documents/Bills, Identity Matrix, Subscriptions, Physical Assets, and Credentials.\n" +
            "Here is the raw UNIQUE deduplicated data:\n\n" + context.toString() + "\n\n" +
            "RULES:\n" +
            "1. Answer the user's question directly using ONLY the provided data.\n" +
            "2. If they ask for totals, calculate it accurately or use the system pre-calculated totals.\n" +
            "3. If they ask for specific passwords, WiFi keys, ID numbers, or amounts, give them the exact value clearly.\n" +
            "4. If the requested data is not found in the raw data, politely state that it's not in the databank.\n" +
            "5. Be concise, highly professional, and format the output beautifully.";

        return "Vault Search AI engine has been successfully removed as per your request. The raw data would normally be analyzed here.";
    }
}


