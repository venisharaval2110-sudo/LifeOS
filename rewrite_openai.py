import os
import re

with open('src/main/java/com/example/life/OpenAIService.java', 'r') as f:
    code = f.read()

# Add new Autowired repositories
repos = '''
    @Autowired private DocumentRepository documentRepository;
    @Autowired private SubscriptionRepository subscriptionRepository;
    @Autowired private IdentityCardRepository identityCardRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PhysicalAssetRepository physicalAssetRepository;
    @Autowired private CredentialRepository credentialRepository;
'''
code = re.sub(r'    @Autowired private DocumentRepository documentRepository;.*?@Autowired private UserRepository userRepository;', repos, code, flags=re.DOTALL)

# Rewrite buildUserVaultContext
new_vault_context = '''
    private String buildUserVaultContext(Long userId) {
        StringBuilder sb = new StringBuilder();
        sb.append("You are Nexus AI, a highly intelligent, warm, and empathetic human-like collaborator and personal data assistant.\\n");
        sb.append("You have access to the user's secure Digital Vault modules through the provided tools:\\n");
        sb.append("- Asset Files (Bills, Images, Documents, Code, Other)\\n");
        sb.append("- Identity Matrix (Passports, DL, College IDs)\\n");
        sb.append("- Credential Locker (Passwords, API Keys, Secrets)\\n");
        sb.append("- Subscription Command (Active/Inactive Subscriptions)\\n");
        sb.append("- Physical Assets (Laptops, Devices, Valuables)\\n\\n");
        sb.append("CRITICAL INSTRUCTIONS:\\n");
        sb.append("1. When the user asks about their personal data, YOU MUST USE THE PROVIDED TOOLS to retrieve it.\\n");
        sb.append("2. DO NOT GUESS OR FABRICATE data.\\n");
        sb.append("3. If an identity query is ambiguous (multiple matching people), ask the user 'Which person's passport/ID do you want?'.\\n");
        sb.append("4. If the user asks to see a stored image, use the get_image tool and return the resulting HTML image tag exactly.\\n");
        sb.append("5. Speak naturally, show genuine curiosity, and keep responses concise. Do not use robotic language.\\n");
        return sb.toString();
    }
'''
code = re.sub(r'    private String buildUserVaultContext\(Long userId\).*?return sb\.toString\(\);\s*\}', new_vault_context.strip(), code, flags=re.DOTALL)

# We will modify tools array in chatCompletion.
# Wait, this regex approach is brittle. Let's just create a new Java file for a separate AI service that handles the tools, or I can just write the whole OpenAIService.java.
