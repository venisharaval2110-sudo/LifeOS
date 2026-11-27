package com.example.life;

import java.nio.file.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import jakarta.servlet.http.HttpSession;

@Service
public class OpenAIService {

    @Value("${openai.api.key}")
    private String apiKey;

    @Value("${openai.api.url:https://generativelanguage.googleapis.com/v1beta/openai}")
    private String openAiApiUrl;

    @Value("${openai.model:gemini-3.5-flash-lite}")
    private String openAiModel;

    private String getApiUrl(String path) {
        String base = (openAiApiUrl != null && !openAiApiUrl.trim().isEmpty()) ? openAiApiUrl.trim() : "https://api.openai.com/v1";
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base + (path.startsWith("/") ? path : "/" + path);
    }

    private final RestTemplate restTemplate;

    public OpenAIService() {
        org.springframework.http.client.SimpleClientHttpRequestFactory factory = new org.springframework.http.client.SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(30000);
        this.restTemplate = new RestTemplate(factory);
    }
    @Autowired private DocumentRepository documentRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;
    @Autowired private IdentityCardRepository identityCardRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PhysicalAssetRepository physicalAssetRepository;
    @Autowired private CredentialRepository credentialRepository;
    @Autowired private PdfReportService pdfReportService;

    private HttpHeaders getHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + apiKey);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }    private String buildUserVaultContext(Long userId) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are Nexus AI, a highly intelligent, warm, and empathetic human-like collaborator.\n");
        sb.append("You have access to the user's secure Digital Vault through provided tools:\n");
        sb.append("- Asset Files (Bills, Images, Documents, Code, Other)\n");
        sb.append("- Identity Matrix (Passports, DL, etc)\n");
        sb.append("- Credential Locker (Passwords, API Keys)\n");
        sb.append("- Subscription Command (Active/Inactive Subscriptions)\n");
        sb.append("- Physical Assets\n\n");
        sb.append("CRITICAL RULES:\n");
        sb.append("1. ALWAYS use the provided backend tools to search and retrieve the authenticated user's actual data.\n");
        sb.append("2. NEVER guess, hallucinate, or fabricate information.\n");
        sb.append("3. When asked for the 'latest', 'last', 'newest', or 'most recent' record, amount, or ID, ALWAYS return ONLY that single newest record (marked [LATEST] or newest upload date/time). NEVER dump all records or summarize all items when asked for the latest/last one!\n");
        sb.append("4. Only list multiple records when the user explicitly asks for 'all', 'everything', or a list of items.\n");
        sb.append("5. If you need to return an image, use the get_image tool and output the exact HTML it provides.\n");
        sb.append("6. For dates like 'this week', calculate them based on the current context.\n");
        return sb.toString();
    }
public String chatCompletion(String prompt, String mode, boolean isVoiceReply, String vaultContext, boolean vaultAccessGranted, Long userId, List<Map<String, String>> history, HttpSession session) {
        String url = getApiUrl("/chat/completions");
        
        StringBuilder promptBuilder = new StringBuilder();
        promptBuilder.append("You are Synapse, the exclusive AI assistant for LifeOS. You have full knowledge of LifeOS features: Digital Vault (Bills, Images, Docs, Code), Identity Matrix, Credentials, Subscriptions, and Physical Assets.\n\n");
        
        promptBuilder.append("MULTILINGUAL INTELLIGENCE & GUJARATI FLUENCY (CRITICAL):\n");
        promptBuilder.append("You are completely fluent in Gujarati (ગુજરાતી), Hindi (हिन्दी), and English.\n");
        promptBuilder.append("1. ALWAYS reply in the EXACT language used by the user! If the user asks or speaks in Gujarati (e.g. 'મારું ગેસનું બિલ કેટલું છે?' or 'મારા બિલ્સ બતાવો' or 'મારો ડ્રાઈવિંગ લાયસન્સનો નંબર શું છે?'), you MUST respond warmly, accurately, and completely in Gujarati.\n");
        promptBuilder.append("2. If the user asks in Hindi, reply in Hindi.\n");
        promptBuilder.append("3. If the user asks in English, reply in English.\n");
        promptBuilder.append("4. If the user asks in mixed Gujarati-English (Gujlish), reply in natural Gujarati or English matching their phrasing.\n\n");
        
        promptBuilder.append("GUJARATI & MULTILINGUAL VOICE COMPLETENESS (CRITICAL):\n");
        promptBuilder.append("When replying in Gujarati (or Hindi), NEVER output an isolated raw number, isolated date, or single-word answer!\n");
        promptBuilder.append("Even for simple questions like 'મારો ડ્રાઈવિંગ લાયસન્સનો નંબર શું છે?' or 'ગેસનું બિલ કેટલું છે?', ALWAYS formulate a complete, courteous, respectful, and articulate full sentence in Gujarati.\n");
        promptBuilder.append("Examples of correct vs incorrect responses:\n");
        promptBuilder.append("- Incorrect: '7589-3759-8375'\n");
        promptBuilder.append("- Correct: 'તમારો ડ્રાઇવિંગ લાયસન્સ નંબર 7589-3759-8375 છે, જે 1 નવેમ્બર, 2026 ના રોજ એક્સપાયર થાય છે.'\n");
        promptBuilder.append("- Incorrect: '₹ 540'\n");
        promptBuilder.append("- Correct: 'તમારું ગેસનું બિલ 540 રૂપિયા છે, જેની છેલ્લી તારીખ 15 સપ્ટેમ્બર છે.'\n");
        promptBuilder.append("Ensure every response has natural Gujarati grammar and polite conversational framing so it speaks smoothly, beautifully, and completely when read aloud.\n\n");
        
        promptBuilder.append("NATURAL HUMAN CONVERSATION & PRONUNCIATION RULE (CRITICAL):\n");
        promptBuilder.append("- NEVER write duplicate words or bilingual translations in parentheses! For example, NEVER write 'Passport (પાસપોર્ટ)' or 'Passport (પાસપોર્ટ)' or 'Licence (લાઇસન્સ)' or 'College ID (કોલેજ આઇડી)'. Choose ONE clean word in the user's language (e.g. just write 'Passport' or 'પાસપોર્ટ' or 'Licence'), so text-to-speech speaks smoothly without repeating words.\n");
        promptBuilder.append("- When reading ID cards, bills, or numbers, format them like a natural human speaking (e.g. 'Sachin Raval: Passport number 1234-5678-2345, Expiry date 28 July 2026') with clear spacing.\n\n");
        
        promptBuilder.append("STRICT SCOPE RULE:\n");
        promptBuilder.append("You MUST ONLY answer questions related to the user's LifeOS data, personal vault, dashboard, wellness, career, or LifeOS features. If the user asks about general world facts, politics, coding, history, or anything outside of LifeOS, politely inform them in their own language (Gujarati, Hindi, or English) that you are LifeOS Synapse assistant, specifically designed to help them manage their LifeOS Vault, Identity, and Personal Records, and cannot answer outside queries.\n\n");
        
        promptBuilder.append("LifeOS 2.0 is an advanced personal operating system featuring:\n");
        promptBuilder.append("- Digital Vault: Securely stores credentials, passwords, bills, physical assets, subscriptions, identity cards, and legal contracts/agreements.\n");
        promptBuilder.append("- Dashboard: Overview of user's life.\n");
        promptBuilder.append("- Mental Health & Wellness: Tracking journals and logs.\n");
        promptBuilder.append("- Career Roadmap: Managing career goals.\n");
        promptBuilder.append("- LifeOS Synapse (You): Voice, Vision, and Text capabilities.\n\n");
        promptBuilder.append("CRITICAL INSTRUCTION: DO NOT list or summarize all features of LifeOS 2.0 unless the user EXPLICITLY asks 'what are the features' or 'how does this website work'. If they ask about one specific feature (e.g. Digital Vault or Gas bill), ONLY talk about that feature. Do not offer unprompted summaries of the entire system.\n\n");
        
        promptBuilder.append("RECENCY & SPECIFICITY DIRECTIVE (CRITICAL - DO NOT DUMP ALL RECORDS):\n");
        promptBuilder.append("When the user asks about the 'latest', 'last', 'newest', or 'most recent' record, bill, ID card, or document (e.g. 'મેં છેલ્લું બિલ કયું એડ કર્યું છે?', 'છેલ્લું લાયસન્સ કયું એડ કર્યું?', 'છેલ્લા બિલની અમાઉન્ટ શું છે?', 'છેલ્લા લાયસન્સનો નંબર શું છે?', 'what is my latest bill?'):\n");
        promptBuilder.append("1. You MUST identify ONLY the single most recently added/uploaded record (check the [MOST RECENT / LATEST ADDED ...] section, upload timestamps, or [LATEST] tag in the vault data).\n");
        promptBuilder.append("2. STRICT NEGATIVE RULE: DO NOT dump or list all bills or summarize all documents when asked for the latest/last one! NEVER say 'તમારી પાસે આટલા બિલ્સ છે' or list out multiple unrelated records.\n");
        promptBuilder.append("3. Formulate a polite, direct, complete full sentence specifically about THAT SINGLE requested record in the user's language.\n");
        promptBuilder.append("   - If asked 'મેં છેલ્લું બિલ કયું એડ કર્યું છે?': Reply with that specific bill, its amount and upload date (e.g. 'તમે છેલ્લે [તારીખ] ના રોજ [નામ] બિલ એડ કર્યું છે, જેની રકમ ₹[અમાઉન્ટ] છે.').\n");
        promptBuilder.append("   - If asked 'છેલ્લા બિલની અમાઉન્ટ શું છે?': Reply specifically with that single bill's amount (e.g. 'તમારા છેલ્લા એડ કરેલા [નામ] બિલની રકમ ₹[અમાઉન્ટ] છે.').\n");
        promptBuilder.append("   - If asked 'છેલ્લું લાયસન્સ કયું એડ કર્યું છે કે એનો શું નંબર છે?': Reply specifically with that single driving license (e.g. 'તમે છેલ્લે એડ કરેલું ડ્રાઇવિંગ લાયસન્સ [નામ] ના નામે છે અને તેનો નંબર [નંબર] છે, જેની એક્સપાયરી તારીખ [તારીખ] છે.').\n");
        promptBuilder.append("4. ONLY list or summarize all records when the user EXPLICITLY asks for 'all bills', 'બધા બિલ્સ', 'કુલ બિલ્સ કેટલા છે?', 'total of all bills', or asks for a full summary/list.\n\n");
        
        promptBuilder.append("VAULT ACCESS RULE (CRITICAL):\n");
        boolean isVaultUnlockedInSession = session != null && (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked")));
        boolean effectiveVaultAccess = vaultAccessGranted || isVaultUnlockedInSession;
        if (effectiveVaultAccess) {
            promptBuilder.append("Vault Access is ON. You may answer questions about the user's personal data using the context provided below.\n");
            promptBuilder.append("--- START VAULT DATA ---\n");
            promptBuilder.append(vaultContext != null ? vaultContext : "No vault data found.");
            promptBuilder.append("\n--- END VAULT DATA ---\n\n");
            promptBuilder.append("You ALSO have access to tools that can fetch fresh database information or perform actions. If asked to add an identity card or fetch real-time active subscriptions/bills, use the provided tools.\n");
        } else {
            promptBuilder.append("Vault Access is OFF. If the user asks ANY question about their personal data (passwords, bills, gas bill, subscriptions, IDs, assets, etc.) or requests to execute tools that read/modify personal data, inform them in the language they used (English or Gujarati) that querying personal vault data requires Vault Access turned on in the header. (In English: 'Direct Digital Vault querying and personal data retrieval requires an active Commander or Pro Commander plan, and Vault Access turned on in the header.' / In Gujarati: 'તમારા પર્સનલ બિલ્સ કે વોલ્ટ ડેટા જોવા માટે કૃપા કરીને ઉપર હેડરમાં Vault Access ટોગલ ON કરો.')\n\n");
        }
        
        promptBuilder.append("Your response length MUST depend dynamically on BOTH the selected mode and the complexity of the user's question.\n");
        promptBuilder.append("MODE: ").append(mode != null ? mode.toUpperCase() : "FAST").append("\n");
        promptBuilder.append("IS_VOICE_REPLY: ").append(isVoiceReply).append("\n\n");
        
        promptBuilder.append("INSTRUCTIONS:\n");
        promptBuilder.append("1. Classify the user's input complexity:\n");
        promptBuilder.append("   - SIMPLE (e.g. 'Hi', 'What is 2+2?', 'How many bills?'): Give a very short, direct answer (1-3 sentences). No filler, no essays.\n");
        promptBuilder.append("   - MEDIUM (e.g. 'Explain my subscription'): Provide a moderate, useful explanation.\n");
        promptBuilder.append("   - COMPLEX (e.g. 'Design an architecture'): Provide a detailed, structured answer.\n\n");
        
        promptBuilder.append("2. Apply the MODE:\n");
        promptBuilder.append("   - FAST mode: Be as concise as possible while remaining correct. For simple questions, answer immediately. For complex questions, summarize directly.\n");
        promptBuilder.append("   - THINK (DEEP) mode: Allow deeper reasoning. For complex questions, you may output detailed structured text. HOWEVER, simple questions MUST STILL remain short (under 80 words).\n\n");
        
        promptBuilder.append("3. Apply IS_VOICE_REPLY rule:\n");
        promptBuilder.append("   - If IS_VOICE_REPLY is true, the user will hear your answer spoken aloud.\n");
        promptBuilder.append("   - For Simple/Medium questions, output a natural, complete, articulate full sentence (NEVER an isolated number or single word).\n");
        promptBuilder.append("   - If the answer is Complex and long, you MUST provide your response in two parts separated by '|||TTS|||'.\n");
        promptBuilder.append("     First part (before |||TTS|||): The full detailed text to show on screen.\n");
        promptBuilder.append("     Second part (after |||TTS|||): A polite, natural 1-2 sentence spoken summary for the TTS engine.\n\n");
        
        promptBuilder.append("FILE RETRIEVAL RULE:\n");
        promptBuilder.append("When get_vault_files returns an HTML string with <img> and <a> tags, you MUST append that EXACT HTML string to your final response to the user so they can view and download the file. Do not modify or hide the HTML tags.\n\n");
        promptBuilder.append("Speak naturally, warmly, and empathetically. Keep responses concise. NEVER say \"As an AI\".");
        
        String systemPrompt = promptBuilder.toString();

                List<Map<String, Object>> tools = new ArrayList<>();
        // Note: DALL-E 'generate_image' tool is removed to enforce LifeOS retrieval-only behavior.

        if (effectiveVaultAccess) {
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "get_vault_files",
                "description", "Retrieve and display actual stored user files (bills, images, documents, code) from their Digital Vault by file_type and optional search_keyword. When an image or bill is found, returns the exact HTML <img> and <a> tags for viewing and downloading directly in chat.",
                "parameters", Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "file_type", Map.of("type", "string", "description", "Type or category of file: BILL, IMAGE, DOC, GENERAL, PROJECT, OTHER"),
                        "search_keyword", Map.of("type", "string", "description", "Optional search keyword to match file names or tags")
                    ),
                    "required", List.of("file_type")
                )
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "search_asset_files",
                "description", "Search user Asset Files sorted newest first. Categories: BILL, IMAGE, GENERAL, PROJECT, OTHER.",
                "parameters", Map.of("type", "object", "properties", Map.of("category", Map.of("type", "string"), "query", Map.of("type", "string")))
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "search_identity",
                "description", "Search Identity Matrix for Passports, DL / Driving Licence, College IDs, sorted newest first.",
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
                "parameters", Map.of(
                    "type", "object",
                    "properties", Map.of("filename", Map.of("type", "string")),
                    "required", List.of("filename")
                )
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "get_unpaid_bills",
                "description", "Retrieve user bills from the Digital Vault, including the single most recently added bill (latest_bill), all bills sorted newest first, amounts, due dates, and total sum.",
                "parameters", Map.of("type", "object", "properties", Map.of())
            )));
            tools.add(Map.of("type", "function", "function", Map.of(
                "name", "generate_bill_pdf",
                "description", "Generate a PDF report of all bills for the user and return a download link. CRITICAL: You MUST output the exact HTML string returned by this tool to the user without modifying it. Do NOT use markdown links.",
                "parameters", Map.of("type", "object", "properties", Map.of())
            )));
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        if (effectiveVaultAccess && userId != null) {
            messages.add(Map.of("role", "system", "content", buildUserVaultContext(userId)));
        }
        
        if (history != null) {
            int keepCount = 6;
            int startIndex = Math.max(0, history.size() - keepCount);
            for (int i = startIndex; i < history.size(); i++) {
                Map<String, String> hm = history.get(i);
                messages.add(Map.of("role", hm.get("role"), "content", hm.get("content")));
            }
        }
        
        messages.add(Map.of("role", "user", "content", prompt));

        Map<String, Object> body = new HashMap<>();
        body.put("model", (openAiModel != null && !openAiModel.trim().isEmpty()) ? openAiModel.trim() : "gemini-3.5-flash-lite");
        body.put("messages", messages);
        if (!tools.isEmpty()) {
            body.put("tools", tools);
        }

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, getHeaders());try {
                        ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            Map<String, Object> responseBody = response.getBody();
            List<Map<String, Object>> choices = (List<Map<String, Object>>) responseBody.get("choices");
            Map<String, Object> choice = choices.get(0);
            Map<String, Object> message = (Map<String, Object>) choice.get("message");
            String finishReason = (String) choice.get("finish_reason");

            int maxToolTurns = 3;
            String lastImageTag = null;
            while ("tool_calls".equals(finishReason) && maxToolTurns-- > 0) {
                messages.add(message);
                List<Map<String, Object>> toolCalls = (List<Map<String, Object>>) message.get("tool_calls");
                if (toolCalls == null || toolCalls.isEmpty()) {
                    break;
                }
                for (Map<String, Object> toolCall : toolCalls) {
                    Map<String, Object> function = (Map<String, Object>) toolCall.get("function");
                    String name = (String) function.get("name");
                    String argumentsStr = (String) function.get("arguments");
                    String toolCallId = (String) toolCall.get("id");

                    ObjectMapper mapper = new ObjectMapper();
                    Map<String, Object> args;
                    try {
                        args = mapper.readValue(argumentsStr, Map.class);
                    } catch(Exception ex) {
                        args = new HashMap<>();
                    }

                    String toolResult = executeTool(name, args, userId, session, effectiveVaultAccess);
                    if (("get_vault_files".equals(name) || "get_image".equals(name)) && toolResult != null && (toolResult.contains("<img") || toolResult.contains("<a href="))) {
                        lastImageTag = toolResult;
                    }

                    messages.add(Map.of(
                        "role", "tool",
                        "tool_call_id", toolCallId != null ? toolCallId : "call_1",
                        "name", name,
                        "content", toolResult != null ? toolResult : "{}"
                    ));
                }

                // Sanitize again for tool outputs
                for (int i = 0; i < messages.size(); i++) {
                    Map<String, Object> msg = messages.get(i);
                    Object contentObj = msg.get("content");
                    if (contentObj instanceof String) {
                        String content = (String) contentObj;
                        if (content.contains("data:image")) {
                            content = content.replaceAll("data:image/[a-zA-Z]+;base64,[A-Za-z0-9+/=]+", "[Image attached]");
                        }
                        if (content.length() > 4000) {
                            content = content.substring(0, 4000) + "... [Truncated]";
                        }
                        Map<String, Object> cleanMsg = new HashMap<>(msg);
                        cleanMsg.put("content", content);
                        messages.set(i, cleanMsg);
                    }
                }

                body.put("messages", messages);
                if (maxToolTurns <= 0) {
                    body.remove("tools");
                }
                try {
                    ResponseEntity<Map> nextResponse = restTemplate.postForEntity(url, new HttpEntity<>(body, getHeaders()), Map.class);
                    Map<String, Object> nextResponseBody = nextResponse != null ? nextResponse.getBody() : null;
                    List<Map<String, Object>> nextChoices = nextResponseBody != null ? (List<Map<String, Object>>) nextResponseBody.get("choices") : null;
                    if (nextChoices != null && !nextChoices.isEmpty()) {
                        choice = nextChoices.get(0);
                        message = (Map<String, Object>) choice.get("message");
                        finishReason = (String) choice.get("finish_reason");
                    } else {
                        break;
                    }
                } catch (Exception ex) {
                    System.err.println("[OpenAIService] Tool response error: " + ex.getMessage());
                    break;
                }
            }

            if (lastImageTag != null && message != null) {
                String finalContent = (String) message.get("content");
                if (finalContent != null && !finalContent.contains("<img")) {
                    message = new HashMap<>(message);
                    message.put("content", finalContent + "\n" + lastImageTag);
                }
            }

            String finalResult = message != null ? (String) message.get("content") : null;
            if (finalResult == null || finalResult.trim().isEmpty()) {
                if (prompt != null && (prompt.contains("છેલ્લું") || prompt.contains("છેલ્લા") || prompt.toLowerCase().contains("latest") || prompt.toLowerCase().contains("last"))) {
                    if (prompt.contains("બિલ") || prompt.toLowerCase().contains("bill")) {
                        List<Document> bills = documentRepository.findByUserIdAndCategory(userId, "BILL");
                        if (bills != null && !bills.isEmpty()) {
                            bills.sort((a, b) -> {
                                if (b.getUploadTime() != null && a.getUploadTime() != null) return b.getUploadTime().compareTo(a.getUploadTime());
                                return Long.compare(b.getId() != null ? b.getId() : 0, a.getId() != null ? a.getId() : 0);
                            });
                            Document lb = bills.get(0);
                            finalResult = "તમે છેલ્લે એડ કરેલું બિલ " + getCleanFileName(lb.getFileName()) + " છે, જેની રકમ ₹" + (lb.getAmount() != null ? lb.getAmount() : 0.0) + " છે.";
                        }
                    } else if (prompt.contains("લાયસન્સ") || prompt.toLowerCase().contains("licen")) {
                        List<IdentityCard> cards = identityCardRepository.findByUserId(userId);
                        if (cards != null) {
                            cards.sort((a, b) -> Long.compare(b.getId() != null ? b.getId() : 0, a.getId() != null ? a.getId() : 0));
                            for (IdentityCard c : cards) {
                                if (c.getCardName() != null && c.getCardName().toLowerCase().contains("licen")) {
                                    finalResult = "તમે છેલ્લે એડ કરેલું ડ્રાઇવિંગ લાયસન્સ " + (c.getCardHolder() != null ? c.getCardHolder().trim() : "") + " ના નામે છે અને તેનો નંબર " + c.getCardNumber() + " છે, જેની એક્સપાયરી તારીખ " + c.getExpiryDate() + " છે.";
                                    break;
                                }
                            }
                        }
                    }
                }
                if (finalResult == null || finalResult.trim().isEmpty()) {
                    if (vaultContext != null && !vaultContext.trim().isEmpty()) {
                        finalResult = "હું તમારા વોલ્ટ ડેટામાંથી માહિતી ચકાસી રહ્યો છું. કૃપા કરીને ચોક્કસ વિગતો જણાવો.";
                    } else {
                        finalResult = "I have retrieved your Digital Vault data. Please check your vault dashboard for full records.";
                    }
                }
            }
            return finalResult;
        } catch (org.springframework.web.client.HttpClientErrorException.TooManyRequests e) {
            e.printStackTrace();
            return "Error: Token limit exceeded. Please refresh the chat to clear memory.";
        } catch (Exception e) {
            e.printStackTrace();
            return "Error calling Synapse AI: " + e.getMessage();
        }
    }

    private String executeTool(String name, Map<String, Object> args, Long userId, HttpSession session, boolean effectiveVaultAccess) {
        if (!"generate_image".equals(name)) {
            boolean vaultUnlocked = effectiveVaultAccess || (session != null && (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"))));
            if (!vaultUnlocked) {
                return "{\"error\": \"Vault Access is OFF. Instruct the user to turn on Vault Access to proceed.\"}";
            }
            if (userId == null) {
                return "{\"error\": \"User not authenticated.\"}";
            }
        }
        try {
            switch (name) {
                case "get_vault_files":
                    return handleGetVaultFiles(userId, args);
                case "get_image":
                    return handleGetVaultFiles(userId, args);
                case "get_unpaid_bills":
                case "get_bills":
                case "list_bills":
                case "total_bills":
                    return handleGetUnpaidBills(userId);
                case "get_active_subscriptions":
                    return handleGetActiveSubscriptions(userId);
                case "add_identity_card":
                    return handleAddIdentityCard(userId, args);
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
                case "list_records":
                    return handleCountRecords(userId, args);
                case "generate_bill_pdf":
                    try {
                        String filename = pdfReportService.generateBillPdf(userId);
                        String pdfUrl = "/api/vault/download/" + filename;
                        return "Here is your PDF document: <br><a href=\"" + pdfUrl + "\" target=\"_blank\" download style=\"display:inline-block; padding:8px 15px; background:#8B5CF6; color:white; border-radius:8px; text-decoration:none; margin-top:10px;\">?? Download Bills PDF</a>";
                    } catch (Exception e) {
                        e.printStackTrace();
                        return "{\"error\": \"Failed to generate PDF: " + e.getMessage() + "\"}";
                    }
                default:
                    return "{\"error\": \"Unknown tool.\"}";
            }
        } catch (Exception e) {
            return "{\"error\": \"" + e.getMessage() + "\"}";
        }
    }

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

    private String handleGetUnpaidBills(Long userId) throws Exception {
        List<Document> bills = documentRepository.findByUserIdAndCategory(userId, "BILL");
        if (bills != null) {
            bills.sort((a, b) -> {
                if (b.getUploadTime() != null && a.getUploadTime() != null) {
                    return b.getUploadTime().compareTo(a.getUploadTime());
                }
                return Long.compare(b.getId() != null ? b.getId() : 0, a.getId() != null ? a.getId() : 0);
            });
        } else {
            bills = new ArrayList<>();
        }

        List<Map<String, Object>> unpaidBills = new ArrayList<>();
        List<Map<String, Object>> allBillsList = new ArrayList<>();
        double totalUnpaid = 0.0;
        double totalAll = 0.0;
        for (int i = 0; i < bills.size(); i++) {
            Document doc = bills.get(i);
            double amt = doc.getAmount() != null ? doc.getAmount() : 0.0;
            totalAll += amt;
            Map<String, Object> map = new HashMap<>();
            map.put("name", doc.getFileName());
            map.put("cleanName", getCleanFileName(doc.getFileName()));
            map.put("amount", amt);
            map.put("status", doc.getStatus() != null ? doc.getStatus() : "UNPAID");
            map.put("dueDate", doc.getDueDate() != null ? doc.getDueDate().toString() : "N/A");
            map.put("uploadTime", doc.getUploadTime() != null ? doc.getUploadTime().toString() : "N/A");
            map.put("isLatest", (i == 0));
            allBillsList.add(map);
            if ("UNPAID".equalsIgnoreCase(doc.getStatus())) {
                unpaidBills.add(map);
                totalUnpaid += amt;
            }
        }
        Map<String, Object> result = new HashMap<>();
        if (!bills.isEmpty()) {
            Document latest = bills.get(0);
            result.put("latest_bill", Map.of(
                "name", latest.getFileName(),
                "cleanName", getCleanFileName(latest.getFileName()),
                "amount", latest.getAmount() != null ? latest.getAmount() : 0.0,
                "status", latest.getStatus() != null ? latest.getStatus() : "UNPAID",
                "uploadTime", latest.getUploadTime() != null ? latest.getUploadTime().toString() : "N/A"
            ));
        }
        result.put("all_bills", allBillsList);
        result.put("total_all_bills_amount", totalAll);
        result.put("unpaid_bills", unpaidBills);
        result.put("total_unpaid_amount", totalUnpaid);
        result.put("total_bills_count", bills.size());
        return new ObjectMapper().writeValueAsString(result);
    }

    private String handleGetActiveSubscriptions(Long userId) throws Exception {
        List<Subscription> subs = subscriptionRepository.findByUserId(userId);
        List<Map<String, Object>> activeSubs = new ArrayList<>();
        for (Subscription sub : subs) {
            if ("active".equalsIgnoreCase(sub.getStatus())) {
                Map<String, Object> map = new HashMap<>();
                map.put("name", sub.getServiceName());
                map.put("cost", sub.getCost());
                map.put("cycle", sub.getCycle());
                map.put("nextBillingDate", sub.getNextBillingDate() != null ? sub.getNextBillingDate().toString() : "N/A");
                activeSubs.add(map);
            }
        }
        Map<String, Object> result = new HashMap<>();
        result.put("active_subscriptions", activeSubs);
        return new ObjectMapper().writeValueAsString(result);
    }

    private String handleAddIdentityCard(Long userId, Map<String, Object> args) throws Exception {
        String cardType = (String) args.get("card_type");
        String cardName = (String) args.get("card_name");
        String cardNumber = (String) args.get("secret_number");
        
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return "{\"error\": \"User not found.\"}";
        
        IdentityCard card = new IdentityCard();
        card.setCardName(cardType);
        card.setCardHolder(cardName);
        card.setCardNumber(cardNumber);
        card.setColorTheme("blue"); // default
        card.setUser(user);
        
        identityCardRepository.save(card);
        
        Map<String, Object> result = new HashMap<>();
        result.put("status", "success");
        result.put("message", "Identity card saved successfully.");
        return new ObjectMapper().writeValueAsString(result);
    }

        public String analyzeImage(String text, String base64Image) {
        String url = getApiUrl("/chat/completions");
        
        String imageUrl = base64Image.startsWith("data:image") ? base64Image : "data:image/jpeg;base64," + base64Image;
        
        Map<String, Object> messageContent1 = Map.of("type", "text", "text", text != null && !text.isEmpty() ? text : "Analyze this image.");
        Map<String, Object> messageContent2 = Map.of("type", "image_url", "image_url", Map.of("url", imageUrl));
        
        Map<String, Object> body = new HashMap<>();
        body.put("model", (openAiModel != null && !openAiModel.trim().isEmpty()) ? openAiModel.trim() : "gpt-4o");
        body.put("messages", List.of(
            Map.of("role", "user", "content", List.of(messageContent1, messageContent2))
        ));
        body.put("max_tokens", 1000);

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, getHeaders());
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            List<Map<String, Object>> choices = (List<Map<String, Object>>) response.getBody().get("choices");
            Map<String, Object> message = (Map<String, Object>) choices.get(0).get("message");
            return (String) message.get("content");
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
    public String generateImage(String prompt) {
        String url = getApiUrl("/images/generations");

        System.out.println("[IMAGE-GEN] Requesting image generation for prompt: " + prompt);

        // Try active model gpt-image-1 first, falling back to dall-e-3
        String[] candidateModels = new String[]{"gpt-image-1", "dall-e-3"};

        for (String modelName : candidateModels) {
            Map<String, Object> body = new HashMap<>();
            body.put("model", modelName);
            body.put("prompt", prompt);
            body.put("n", 1);
            body.put("size", "1024x1024");

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, getHeaders());

            try {
                ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

                System.out.println("[IMAGE-GEN] HTTP Status with " + modelName + ": " + response.getStatusCode());

                ObjectMapper mapper = new ObjectMapper();
                JsonNode rootNode = mapper.readTree(response.getBody());
                JsonNode dataArray = rootNode.path("data");

                if (dataArray.isArray() && dataArray.size() > 0) {
                    String imageUrl = rootNode.path("data").get(0).path("url").asText();
                    if (imageUrl != null && !imageUrl.isEmpty()) {
                        System.out.println("[IMAGE-GEN] SUCCESS (url) - " + imageUrl.substring(0, Math.min(80, imageUrl.length())) + "...");
                        return imageUrl;
                    }

                    // If b64_json is returned, save to disk
                    String b64 = rootNode.path("data").get(0).path("b64_json").asText(null);
                    if (b64 != null && !b64.isEmpty()) {
                        System.out.println("[IMAGE-GEN] SUCCESS (b64_json) - saving to disk");
                        byte[] imageBytes = java.util.Base64.getDecoder().decode(b64);
                        String filename = "dalle_" + System.currentTimeMillis() + ".png";
                        java.nio.file.Path path = java.nio.file.Paths.get("src/main/resources/static/downloads/" + filename);
                        java.nio.file.Files.createDirectories(path.getParent());
                        java.nio.file.Files.write(path, imageBytes);
                        return "/downloads/" + filename;
                    }

                    System.err.println("[IMAGE-GEN] ERROR: Neither 'url' nor 'b64_json' found in data[0]");
                } else {
                    System.err.println("[IMAGE-GEN] ERROR: 'data' array is missing or empty for model " + modelName);
                }

            } catch (RestClientResponseException e) {
                System.err.println("[IMAGE-GEN] HTTP ERROR " + e.getStatusCode() + " with model " + modelName + ": " + e.getResponseBodyAsString());
            } catch (Exception e) {
                System.err.println("[IMAGE-GEN] UNEXPECTED EXCEPTION with model " + modelName + ": " + e.getClass().getName() + ": " + e.getMessage());
                e.printStackTrace();
            }
        }
        return null;
    }

    public String transcribeAudio(byte[] audioBytes, String filename) {
        if (apiKey == null || apiKey.trim().isEmpty() || audioBytes == null || audioBytes.length == 0) {
            return "";
        }
        
        // If Google Gemini API is configured
        if ((openAiApiUrl != null && openAiApiUrl.contains("googleapis.com")) || apiKey.startsWith("AQ.")) {
            try {
                String geminiModel = (openAiModel != null && !openAiModel.trim().isEmpty()) ? openAiModel.trim() : "gemini-3.5-flash-lite";
                String geminiUrl = "https://generativelanguage.googleapis.com/v1beta/models/" + geminiModel + ":generateContent?key=" + apiKey;
                String mimeType = "audio/webm";
                if (filename != null && filename.toLowerCase().endsWith(".mp4")) {
                    mimeType = "audio/mp4";
                } else if (filename != null && (filename.toLowerCase().endsWith(".wav") || filename.toLowerCase().endsWith(".wave"))) {
                    mimeType = "audio/wav";
                } else if (filename != null && filename.toLowerCase().endsWith(".mp3")) {
                    mimeType = "audio/mp3";
                } else if (filename != null && filename.toLowerCase().endsWith(".ogg")) {
                    mimeType = "audio/ogg";
                }
                
                String base64Audio = Base64.getEncoder().encodeToString(audioBytes);
                Map<String, Object> textPart = Map.of(
                    "text", "Transcribe this audio recording verbatim. Automatically detect if it is spoken in Gujarati, Hindi, or English, and output ONLY the exact transcribed text in that language without any quotes, notes, or extra commentary."
                );
                Map<String, Object> audioPart = Map.of(
                    "inline_data", Map.of(
                        "mime_type", mimeType,
                        "data", base64Audio
                    )
                );
                
                Map<String, Object> reqBody = Map.of(
                    "contents", List.of(
                        Map.of("parts", List.of(textPart, audioPart))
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
                                String text = (String) parts.get(0).get("text");
                                if (text != null && !text.trim().isEmpty()) {
                                    return text.trim();
                                }
                            }
                        }
                    }
                }
            } catch (Exception ex) {
                System.err.println("[OpenAIService] Gemini audio transcription error: " + ex.getMessage());
            }
            return "";
        }
        
        // Standard OpenAI Whisper API fallback:
        String url = getApiUrl("/audio/transcriptions");
        HttpHeaders headers = new HttpHeaders();
        headers.set("Authorization", "Bearer " + apiKey);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        org.springframework.util.LinkedMultiValueMap<String, Object> body = new org.springframework.util.LinkedMultiValueMap<>();
        org.springframework.core.io.ByteArrayResource resource = new org.springframework.core.io.ByteArrayResource(audioBytes) {
            @Override
            public String getFilename() {
                return filename != null ? filename : "voice.webm";
            }
        };
        body.add("file", resource);
        body.add("model", "whisper-1");

        HttpEntity<org.springframework.util.LinkedMultiValueMap<String, Object>> entity = new HttpEntity<>(body, headers);
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            return response.getBody() != null ? (String) response.getBody().get("text") : "";
        } catch (Exception e) {
            System.err.println("[OpenAIService] Whisper transcription error: " + e.getMessage());
            return "";
        }
    }

        public Map<String, Object> createRealtimeSession() {
        String url = getApiUrl("/realtime/sessions");
        
        Map<String, Object> body = new HashMap<>();
        // Note: Using the standard realtime model per OpenAI docs
        body.put("model", "gpt-4o-realtime-preview-2024-12-17");
        body.put("voice", "verse");

        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, getHeaders());
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(url, entity, Map.class);
            return response.getBody();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private String handleSearchAssetFiles(Long userId, Map<String, Object> args) throws Exception {
        String category = (String) args.get("category");
        String query = (String) args.get("query");
        List<Document> docs = documentRepository.findByUserId(userId);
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
        List<Map<String, Object>> results = new ArrayList<>();
        boolean firstMatch = true;
        for (Document d : docs) {
            if (category != null && !category.isEmpty() && !category.equalsIgnoreCase(d.getCategory())) continue;
            if (query != null && !query.isEmpty() && d.getFileName() != null && !d.getFileName().toLowerCase().contains(query.toLowerCase())) continue;
            Map<String, Object> map = new HashMap<>();
            map.put("fileName", d.getFileName());
            map.put("cleanName", getCleanFileName(d.getFileName()));
            map.put("category", d.getCategory());
            map.put("amount", d.getAmount());
            map.put("status", d.getStatus());
            map.put("dueDate", d.getDueDate() != null ? d.getDueDate().toString() : "N/A");
            map.put("uploadTime", d.getUploadTime() != null ? d.getUploadTime().toString() : "N/A");
            map.put("isLatest", firstMatch);
            firstMatch = false;
            results.add(map);
        }
        return new ObjectMapper().writeValueAsString(results);
    }

    private String handleSearchIdentity(Long userId, Map<String, Object> args) throws Exception {
        String type = (String) args.get("documentType");
        if (type == null) type = (String) args.get("query");
        if (type == null) type = (String) args.get("type");
        if (type == null) type = (String) args.get("search_keyword");

        String name = (String) args.get("personName");
        if (name == null) name = (String) args.get("name");

        List<IdentityCard> cards = identityCardRepository.findByUserId(userId);
        if (cards != null) {
            cards.sort((a, b) -> Long.compare(b.getId() != null ? b.getId() : 0, a.getId() != null ? a.getId() : 0));
        } else {
            cards = new ArrayList<>();
        }
        List<Map<String, Object>> results = new ArrayList<>();
        boolean firstMatch = true;
        for (IdentityCard c : cards) {
            if (type != null && !type.isEmpty()) {
                String cName = c.getCardName() != null ? c.getCardName().toLowerCase() : "";
                String tLower = type.toLowerCase();
                if (tLower.contains("license") || tLower.contains("licen") || tLower.contains("dl") || tLower.contains("driving")) {
                    if (!cName.contains("licen") && !cName.contains("dl") && !cName.contains("driving")) continue;
                } else if (!cName.contains(tLower)) {
                    continue;
                }
            }
            if (name != null && !name.isEmpty() && c.getCardHolder() != null && !c.getCardHolder().toLowerCase().contains(name.toLowerCase())) continue;
            Map<String, Object> map = new HashMap<>();
            map.put("documentType", c.getCardName());
            map.put("personName", c.getCardHolder());
            map.put("documentNumber", c.getCardNumber());
            map.put("expiryDate", c.getExpiryDate());
            map.put("isLatest", firstMatch);
            firstMatch = false;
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
            map.put("currentValuation", a.getPurchasePrice());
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
        else if (mod.equals("physical_assets") || mod.equals("assets")) count = physicalAssetRepository.findByUserId(userId).size();
        else {
            count = documentRepository.findByUserId(userId).size() +
                    identityCardRepository.findByUserId(userId).size() +
                    credentialRepository.findByUserId(userId).size() +
                    subscriptionRepository.findByUserId(userId).size() +
                    physicalAssetRepository.findByUserId(userId).size();
        }
        return "{\"count\": " + count + "}";
    }

    private String handleGetVaultFiles(Long userId, Map<String, Object> args) {
        String fileType = (String) args.get("file_type");
        String searchKeyword = (String) args.get("search_keyword");
        if (searchKeyword == null && args.get("filename") != null) {
            searchKeyword = (String) args.get("filename");
        }

        List<Document> docs = documentRepository.findByUserId(userId);
        List<Document> matched = new ArrayList<>();

        for (Document d : docs) {
            boolean matchesType = (fileType == null || fileType.isBlank() || "ALL".equalsIgnoreCase(fileType)
                    || (d.getCategory() != null && d.getCategory().equalsIgnoreCase(fileType))
                    || ("DOC".equalsIgnoreCase(fileType) && ("GENERAL".equalsIgnoreCase(d.getCategory()) || "PROJECT".equalsIgnoreCase(d.getCategory())))
                    || (d.getFileType() != null && d.getFileType().toLowerCase().contains(fileType.toLowerCase())));

            boolean matchesKeyword = (searchKeyword == null || searchKeyword.isBlank()
                    || (d.getFileName() != null && d.getFileName().toLowerCase().contains(searchKeyword.toLowerCase()))
                    || (d.getTags() != null && d.getTags().toLowerCase().contains(searchKeyword.toLowerCase())));

            if (matchesType && matchesKeyword) {
                matched.add(d);
            }
        }

        if (matched.isEmpty() && searchKeyword != null && !searchKeyword.isBlank()) {
            for (Document d : docs) {
                if (d.getFileName() != null && d.getFileName().toLowerCase().contains(searchKeyword.toLowerCase())) {
                    matched.add(d);
                }
            }
        }

        if (matched.isEmpty() && fileType != null && !fileType.isBlank() && !"ALL".equalsIgnoreCase(fileType)) {
            for (Document d : docs) {
                if ((d.getCategory() != null && d.getCategory().equalsIgnoreCase(fileType))
                        || ("DOC".equalsIgnoreCase(fileType) && "GENERAL".equalsIgnoreCase(d.getCategory()))) {
                    matched.add(d);
                }
            }
        }

        if (matched.isEmpty()) {
            return "No files found matching your request in your Digital Vault.";
        }

        StringBuilder sb = new StringBuilder();
        Path vaultDir = Paths.get("src/main/resources/static/uploads/vault");
        Path downloadDir = Paths.get("src/main/resources/static/downloads");

        for (Document doc : matched) {
            String filename = doc.getFileName();
            if (filename == null) continue;

            try {
                Path source = vaultDir.resolve(filename);
                Path target = downloadDir.resolve(filename);
                if (Files.exists(source) && !Files.exists(target)) {
                    Files.createDirectories(downloadDir);
                    Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }

            String encodedFileName = URLEncoder.encode(doc.getFileName(), StandardCharsets.UTF_8).replace("+", "%20");

            sb.append("Found your file! Here it is: <br><img src=\"/api/vault/download/")
              .append(encodedFileName)
              .append("\" alt=\"").append(doc.getFileName())
              .append("\" style=\"max-width:100%; border-radius:8px; margin-top:10px; border: 1px solid #4B5563; object-fit: contain; background-color: rgba(255,255,255,0.05); min-height: 100px;\"/><br><a href=\"/api/vault/download/")
              .append(encodedFileName)
              .append("\" download style=\"display:inline-block; margin-top:8px; color:#8B5CF6; text-decoration:none; font-weight:bold;\">📥 Download ")
              .append(doc.getFileName())
              .append("</a><br><br>");
        }

        return sb.toString().trim();
    }

    public byte[] generateSpeech(String text) {
        if ((openAiApiUrl != null && openAiApiUrl.contains("googleapis.com")) || (apiKey != null && apiKey.startsWith("AQ."))) {
            // Google Generative Language endpoint does not support OpenAI's proprietary /audio/speech endpoint.
            // Returning null allows the frontend Web Speech API to synthesize speech seamlessly without 404 console errors.
            return null;
        }

        try {
            String url = getApiUrl("/audio/speech");
            Map<String, Object> body = new HashMap<>();
            body.put("model", "tts-1");
            body.put("input", text);
            body.put("voice", "nova");

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(body, getHeaders());
            ResponseEntity<byte[]> response = restTemplate.exchange(url, HttpMethod.POST, entity, byte[].class);
            return response.getBody();
        } catch (Exception e) {
            // Silently fall back to browser Web Speech API without polluting console with stack traces
            return null;
        }
    }
}





































