# OpenAI Integration README

## Architecture Overview
The existing local/placeholder LLM integration (using Ollama/Spring AI) has been completely removed and replaced with a native Spring `RestClient`-based OpenAI integration.

### Text Chat
- **Endpoint**: `POST /api/ai/chat`
- **Model**: `gpt-6-luna` (configurable)
- **Flow**: Frontend sends JSON `{"message":"...", "conversationId":"..."}` to backend. Backend calls OpenAI `v1/chat/completions` API via `OpenAIService` and returns the generated text.

### Realtime Voice (LiveVoice)
- **Endpoint**: `POST /api/ai/realtime/session`
- **Model**: `gpt-realtime-2.1` (configurable)
- **Flow**: Browser requests an ephemeral session token from backend. Backend securely authenticates with OpenAI and returns the token. Browser establishes a WebRTC `RTCPeerConnection` directly with OpenAI using the ephemeral token.

### Fallback Voice
- **Endpoint**: `POST /api/ai/voice`
- **Models**: `gpt-4o-transcribe` (STT), `gpt-6-luna` (Text), `gpt-4o-mini-tts` (TTS)
- **Flow**: When WebRTC is unsupported or fails, `MediaRecorder` collects audio chunks, sends `multipart/form-data` to the backend. Backend performs sequential STT -> Chat Completion -> TTS and returns transcript, reply text, and Base64-encoded audio.

## Environment Variables
The following environment variables MUST be set for the application to function:

```properties
OPENAI_API_KEY=your-secret-key
OPENAI_TEXT_MODEL=gpt-6-luna
OPENAI_REALTIME_MODEL=gpt-realtime-2.1
OPENAI_TRANSCRIPTION_MODEL=gpt-4o-transcribe
OPENAI_TTS_MODEL=gpt-4o-mini-tts
```

## Security Notes
- The raw `OPENAI_API_KEY` is NEVER sent to the browser.
- The browser only receives an ephemeral session token valid for a single WebRTC connection.
- All AI endpoints are secured by the existing Spring Security session (`loggedInUser`).
- Vault Context is securely queried backend-side using the `currentUserId` to prevent cross-account data leakage.
