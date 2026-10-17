import re

with open('src/main/java/com/example/life/OpenAIService.java', 'r', encoding='utf-8') as f:
    code = f.read()

# Add missing repositories
repo_block_new = '''
    @Autowired private DocumentRepository documentRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;
    @Autowired private IdentityCardRepository identityCardRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PhysicalAssetRepository physicalAssetRepository;
    @Autowired private CredentialRepository credentialRepository;
'''
code = re.sub(r'    @Autowired private DocumentRepository documentRepository;.*?@Autowired private UserRepository userRepository;', repo_block_new.strip(), code, flags=re.DOTALL)

# Replace buildUserVaultContext
new_context_method = '''
    private String buildUserVaultContext(Long userId) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are Nexus AI, a highly intelligent, warm, and empathetic human-like collaborator.\\n");
        sb.append("You have access to the user's secure Digital Vault through provided tools:\\n");
        sb.append("- Asset Files (Bills, Images, Documents, Code, Other)\\n");
        sb.append("- Identity Matrix (Passports, DL, etc)\\n");
        sb.append("- Credential Locker (Passwords, API Keys)\\n");
        sb.append("- Subscription Command (Active/Inactive Subscriptions)\\n");
        sb.append("- Physical Assets\\n\\n");
        sb.append("CRITICAL RULES:\\n");
        sb.append("1. ALWAYS use the provided backend tools to search and retrieve the authenticated user's actual data.\\n");
        sb.append("2. NEVER guess, hallucinate, or fabricate information.\\n");
        sb.append("3. If multiple records match (e.g. multiple laptops or multiple people with a passport), list them and ask the user to clarify.\\n");
        sb.append("4. If you need to return an image, use the get_image tool and output the exact HTML it provides.\\n");
        sb.append("5. For dates like 'this week' or 'next month', calculate them based on the current context.\\n");
        return sb.toString();
    }
'''
code = re.sub(r'    private String buildUserVaultContext\(Long userId\).*?return sb\.toString\(\);\s*\}', new_context_method.strip(), code, flags=re.DOTALL)

# Replace tools initialization block in chatCompletion
old_tools = r'        List<Map<String, Object>> tools = new ArrayList<>\(\);.*?        if \(vaultAccessGranted\) \{.*?        \}'
new_tools = '''
        List<Map<String, Object>> tools = new ArrayList<>();
        tools.add(Map.of("type", "function", "function", Map.of(
            "name", "generate_image",
            "description", "Generate a NEW AI image based on prompt.",
            "parameters", Map.of("type", "object", "properties", Map.of("prompt", Map.of("type", "string")), "required", List.of("prompt"))
        )));
        
        if (vaultAccessGranted) {
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "search_asset_files",
                "description", "Search user Asset Files. Categories: BILL, IMAGE, GENERAL, PROJECT, OTHER.",
                "parameters", Map.of("type", "object", "properties", Map.of("category", Map.of("type", "string"), "query", Map.of("type", "string")))
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "search_identity",
                "description", "Search Identity Matrix for Passports, DL, College IDs.",
                "parameters", Map.of("type", "object", "properties", Map.of("documentType", Map.of("type", "string"), "personName", Map.of("type", "string")))
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "search_credentials",
                "description", "Search Credential Locker for passwords and API keys.",
                "parameters", Map.of("type", "object", "properties", Map.of("service", Map.of("type", "string"), "category", Map.of("type", "string")))
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "search_subscriptions",
                "description", "Search active subscriptions.",
                "parameters", Map.of("type", "object", "properties", Map.of("service", Map.of("type", "string")))
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "search_physical_assets",
                "description", "Search physical assets and valuations.",
                "parameters", Map.of("type", "object", "properties", Map.of("assetName", Map.of("type", "string")))
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "count_records",
                "description", "Count total records for a specific module (bills, images, documents, code, other, identity, credentials, subscriptions, physical_assets).",
                "parameters", Map.of("type", "object", "properties", Map.of("module", Map.of("type", "string")))
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "get_image",
                "description", "Fetch an existing stored image by filename and return its HTML tag.",
                "parameters", Map.of("type", "object", "properties", Map.of("filename", Map.of("type", "string")))
            )));
        }
'''
code = re.sub(old_tools, new_tools.strip('\n'), code, flags=re.DOTALL)


# Replace executeTool and handlers
old_handlers = r'    private String executeTool\(String name, Map<String, Object> args, Long userId\).*'
new_handlers = '''
    private String executeTool(String name, Map<String, Object> args, Long userId) {
        if (userId == null && !"generate_image".equals(name)) return "{\\"error\\": \\"User not authenticated or Vault Access not granted.\\"}";
        try {
            switch (name) {
                case "generate_image":
                    String imagePrompt = (String) args.get("prompt");
                    String imageUrl = generateImage(imagePrompt);
                    if (imageUrl != null && !imageUrl.isEmpty()) {
                        return "Success! Here is the image: <img src=\\"" + imageUrl + "\\" style=\\"max-width:100%; border-radius:12px; margin-top:10px; border: 1px solid rgba(139,92,246,0.3);\\" alt=\\"Generated Image\\"/>";
                    }
                    return "Error: API failure.";
                case "search_asset_files":
                    return handleSearchAssetFiles(userId, args);
                case "search_identity":
                    return handleSearchIdentity(userId, args);
                case "search_credentials":
                    return handleSearchCredentials(userId, args);
                case "search_subscriptions":
                    return handleSearchSubscriptions(userId, args);
                case "search_physical_assets":
                    return handleSearchPhysicalAssets(userId, args);
                case "count_records":
                    return handleCountRecords(userId, args);
                case "get_image":
                    return handleGetImage(userId, args);
                default:
                    return "{\\"error\\": \\"Unknown tool.\\"}";
            }
        } catch (Exception e) {
            return "{\\"error\\": \\"" + e.getMessage() + "\\"}";
        }
    }

    private String handleSearchAssetFiles(Long userId, Map<String, Object> args) throws Exception {
        String category = (String) args.get("category");
        String query = (String) args.get("query");
        List<Document> docs = documentRepository.findByUserId(userId);
        List<Map<String, Object>> results = new ArrayList<>();
        for (Document d : docs) {
            if (category != null && !category.isEmpty() && !category.equalsIgnoreCase(d.getCategory())) continue;
            if (query != null && !query.isEmpty() && d.getFileName() != null && !d.getFileName().toLowerCase().contains(query.toLowerCase())) continue;
            Map<String, Object> map = new HashMap<>();
            map.put("fileName", d.getFileName());
            map.put("category", d.getCategory());
            map.put("amount", d.getAmount());
            map.put("status", d.getStatus());
            map.put("dueDate", d.getDueDate() != null ? d.getDueDate().toString() : "N/A");
            results.add(map);
        }
        return new ObjectMapper().writeValueAsString(results);
    }

    private String handleSearchIdentity(Long userId, Map<String, Object> args) throws Exception {
        String type = (String) args.get("documentType");
        String name = (String) args.get("personName");
        List<IdentityCard> cards = identityCardRepository.findByUserId(userId);
        List<Map<String, Object>> results = new ArrayList<>();
        for (IdentityCard c : cards) {
            if (type != null && !type.isEmpty() && c.getCardName() != null && !c.getCardName().toLowerCase().contains(type.toLowerCase())) continue;
            if (name != null && !name.isEmpty() && c.getCardHolder() != null && !c.getCardHolder().toLowerCase().contains(name.toLowerCase())) continue;
            Map<String, Object> map = new HashMap<>();
            map.put("documentType", c.getCardName());
            map.put("personName", c.getCardHolder());
            map.put("documentNumber", c.getCardNumber());
            map.put("expiryDate", c.getExpiryDate());
            results.add(map);
        }
        return new ObjectMapper().writeValueAsString(results);
    }

    private String handleSearchCredentials(Long userId, Map<String, Object> args) throws Exception {
        String service = (String) args.get("service");
        List<Credential> creds = credentialRepository.findByUserId(userId);
        List<Map<String, Object>> results = new ArrayList<>();
        for (Credential c : creds) {
            if (service != null && !service.isEmpty() && c.getTitle() != null && !c.getTitle().toLowerCase().contains(service.toLowerCase())) continue;
            Map<String, Object> map = new HashMap<>();
            map.put("service", c.getTitle());
            map.put("username", c.getUsername());
            map.put("password", c.getSecretValue());
            map.put("category", c.getCategory());
            results.add(map);
        }
        return new ObjectMapper().writeValueAsString(results);
    }

    private String handleSearchSubscriptions(Long userId, Map<String, Object> args) throws Exception {
        String service = (String) args.get("service");
        List<Subscription> subs = subscriptionRepository.findByUserId(userId);
        List<Map<String, Object>> results = new ArrayList<>();
        for (Subscription s : subs) {
            if (service != null && !service.isEmpty() && s.getServiceName() != null && !s.getServiceName().toLowerCase().contains(service.toLowerCase())) continue;
            Map<String, Object> map = new HashMap<>();
            map.put("service", s.getServiceName());
            map.put("cost", s.getCost());
            map.put("cycle", s.getCycle());
            map.put("nextBillingDate", s.getNextBillingDate() != null ? s.getNextBillingDate().toString() : "N/A");
            map.put("status", s.getStatus());
            results.add(map);
        }
        return new ObjectMapper().writeValueAsString(results);
    }

    private String handleSearchPhysicalAssets(Long userId, Map<String, Object> args) throws Exception {
        String assetName = (String) args.get("assetName");
        List<PhysicalAsset> assets = physicalAssetRepository.findByUserId(userId);
        List<Map<String, Object>> results = new ArrayList<>();
        for (PhysicalAsset a : assets) {
            if (assetName != null && !assetName.isEmpty() && a.getName() != null && !a.getName().toLowerCase().contains(assetName.toLowerCase())) continue;
            Map<String, Object> map = new HashMap<>();
            map.put("assetName", a.getName());
            map.put("category", a.getCategory());
            map.put("purchasePrice", a.getPurchasePrice());
            map.put("currentValuation", a.getPurchasePrice()); // Assuming simplified valuation
            map.put("purchaseDate", a.getPurchaseDate() != null ? a.getPurchaseDate().toString() : "N/A");
            map.put("warrantyExpiry", a.getWarrantyExpiry() != null ? a.getWarrantyExpiry().toString() : "N/A");
            map.put("serialNumber", a.getSerialNumber());
            results.add(map);
        }
        return new ObjectMapper().writeValueAsString(results);
    }

    private String handleCountRecords(Long userId, Map<String, Object> args) {
        String mod = (String) args.get("module");
        if (mod == null) mod = "";
        mod = mod.toLowerCase();
        long count = 0;
        if (mod.equals("bills")) count = documentRepository.countByUserIdAndCategory(userId, "BILL");
        else if (mod.equals("images")) count = documentRepository.countByUserIdAndCategory(userId, "IMAGE");
        else if (mod.equals("documents")) count = documentRepository.countByUserIdAndCategory(userId, "GENERAL");
        else if (mod.equals("code")) count = documentRepository.countByUserIdAndCategory(userId, "PROJECT");
        else if (mod.equals("other")) count = documentRepository.countByUserIdAndCategory(userId, "OTHER");
        else if (mod.equals("identity")) count = identityCardRepository.findByUserId(userId).size();
        else if (mod.equals("credentials")) count = credentialRepository.findByUserId(userId).size();
        else if (mod.equals("subscriptions")) count = subscriptionRepository.findByUserId(userId).size();
        else if (mod.equals("physical_assets")) count = physicalAssetRepository.findByUserId(userId).size();
        else {
            count = documentRepository.findByUserId(userId).size() +
                    identityCardRepository.findByUserId(userId).size() +
                    credentialRepository.findByUserId(userId).size() +
                    subscriptionRepository.findByUserId(userId).size() +
                    physicalAssetRepository.findByUserId(userId).size();
        }
        return "{\\"count\\": " + count + "}";
    }

    private String handleGetImage(Long userId, Map<String, Object> args) {
        String filename = (String) args.get("filename");
        List<Document> docs = documentRepository.findByUserIdAndCategory(userId, "IMAGE");
        for (Document d : docs) {
            if (d.getFileName() != null && d.getFileName().equalsIgnoreCase(filename)) {
                // Return an image tag. In a real system, we'd have a download endpoint. 
                // Since this is LifeOS 2.0, we can use a mock endpoint or base64 if it's stored.
                // Assuming it's in /assets/vault/ or similar. We will just use a fake rendering URL or /api/vault/file/id
                return "Success! Image found. <img src=\\"/api/vault/file/" + d.getId() + "\\" style=\\"max-width:100%; border-radius:12px; margin-top:10px; border: 1px solid rgba(139,92,246,0.3);\\" alt=\\"" + filename + "\\"/>";
            }
        }
        return "{\\"error\\": \\"Image not found.\\"}";
    }

    public byte[] generateSpeech(String text) {
        String url = "https://api.openai.com/v1/audio/speech";
        
        Map<String, Object> body = new HashMap<>();
        body.put("model", "tts-1");
        body.put("input", text);
        body.put("voice", "nova");
        
        try {
            ResponseEntity<byte[]> response = restTemplate.postForEntity(url, new HttpEntity<>(body, getHeaders()), byte[].class);
            return response.getBody();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public String generateImage(String prompt) {
        String url = "https://api.openai.com/v1/images/generations";
        Map<String, Object> body = new HashMap<>();
        body.put("model", "gpt-image-1");
        body.put("prompt", prompt);
        body.put("n", 1);
        body.put("size", "1024x1024");
        
        try {
            ResponseEntity<String> response = restTemplate.postForEntity(url, new HttpEntity<>(body, getHeaders()), String.class);
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response.getBody());
            JsonNode dataArray = root.path("data");
            if (dataArray.isArray() && dataArray.size() > 0) {
                JsonNode firstImage = dataArray.get(0);
                if (firstImage.has("url")) {
                    return firstImage.get("url").asText();
                } else if (firstImage.has("b64_json")) {
                    return "data:image/png;base64," + firstImage.get("b64_json").asText();
                }
            }
            return null;
        } catch (RestClientResponseException e) {
            System.err.println("OpenAI API Error: " + e.getResponseBodyAsString());
            return null;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
'''
code = re.sub(old_handlers, new_handlers.strip(), code, flags=re.DOTALL)

with open('src/main/java/com/example/life/OpenAIService.java', 'w', encoding='utf-8') as f:
    f.write(code)

print("Done replacing OpenAIService.java")
