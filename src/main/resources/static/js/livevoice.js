// --- LIVEVOICE REALTIME & FALLBACK IMPLEMENTATION ---
let peerConnection = null;
let localStream = null;
let mediaRecorder = null;
let audioChunks = [];
let audioElement = new Audio();
let speechRecognition = null;
audioElement.autoplay = true;

async function startLiveVoiceSession() {
    // If AI is currently speaking, clicking Mic should stop the audio
    if (audioElement && !audioElement.paused) {
        audioElement.pause();
        audioElement.currentTime = 0;
        const stopBtn = document.getElementById('stopSpeakingButton');
        if (stopBtn) stopBtn.style.display = 'none';
    }
    if ('speechSynthesis' in window) {
        try { window.speechSynthesis.cancel(); } catch(e) {}
    }
    const stopBtn = document.getElementById('stopSpeakingButton');
    if (stopBtn) stopBtn.style.display = 'none';
    const micBtn = document.getElementById('micBtn');
    const promptInput = document.getElementById('promptInput');
    
    if (isRecording) {
        stopLiveVoice();
        return;
    }

    isRecording = true;
    micBtn.classList.add("recording-pulse");
    promptInput.placeholder = "Connecting LiveVoice...";

    try {
        // Get Microphone
        localStream = await navigator.mediaDevices.getUserMedia({ audio: true });
        
                // Force Fallback Voice to satisfy User's explicit UX requirements
        // (Manual stop, live transcription, no auto-send via VAD)
        startFallbackVoice();
        /*
        try {
            console.warn("WebRTC failed, switching to Fallback Voice:", webrtcErr);
            startFallbackVoice();
        }*/
    } catch (err) {
        console.error("Microphone access denied or error:", err);
        stopLiveVoice();
        alert("Could not access microphone.");
    }
}

function startFallbackVoice() {
    const promptInput = document.getElementById('promptInput');
    promptInput.placeholder = "Listening...";
    promptInput.value = ""; // Clear existing text for fresh transcription
    
    // Live Browser Transcription Overlay
    if ('webkitSpeechRecognition' in window || 'SpeechRecognition' in window) {
        const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition;
        speechRecognition = new SpeechRecognition();
        speechRecognition.continuous = true;
        speechRecognition.interimResults = true;
        speechRecognition.onresult = (event) => {
            let interim = '';
            let final = '';
            for (let i = event.resultIndex; i < event.results.length; ++i) {
                if (event.results[i].isFinal) final += event.results[i][0].transcript;
                else interim += event.results[i][0].transcript;
            }
            promptInput.value = final + interim;
        };
        try { speechRecognition.start(); } catch(e) {}
    }
    
    mediaRecorder = new MediaRecorder(localStream);mediaRecorder.ondataavailable = e => {
        if (e.data.size > 0) audioChunks.push(e.data);
    };
    mediaRecorder.onstop = async () => {
        promptInput.placeholder = "Processing Fallback Voice...";
        
        let mimeType = 'audio/webm';
        if (MediaRecorder.isTypeSupported('audio/mp4')) mimeType = 'audio/mp4';
        const audioBlob = new Blob(audioChunks, { type: mimeType });
        audioChunks = [];

        const formData = new FormData();
        formData.append('audio', audioBlob, 'voice.webm');
        
        try {
            const res = await fetch('/api/nexus/voice', { method: 'POST', body: formData });
            if (res.ok) {
                const data = await res.json();
                if (data.transcript && data.transcript.trim().length > 0) {
                    promptInput.value = data.transcript.trim();
                    window.voiceReplyExpected = true;
                } else if (promptInput.value && promptInput.value.trim().length > 0) {
                    window.voiceReplyExpected = true;
                }
            } else {
                if (promptInput.value && promptInput.value.trim().length > 0) {
                    window.voiceReplyExpected = true;
                }
            }
        } catch (err) {
            console.error("Voice processing fallback:", err);
            if (promptInput.value && promptInput.value.trim().length > 0) {
                window.voiceReplyExpected = true;
            }
        } finally {
            promptInput.placeholder = "Ask anything...";
        }
    };
    mediaRecorder.start();
}

function stopLiveVoice() {
    isRecording = false;
    const micBtn = document.getElementById('micBtn');
    const promptInput = document.getElementById('promptInput');
    
    if (micBtn) micBtn.classList.remove("recording-pulse");
    if (promptInput) promptInput.placeholder = "Ask anything...";
    
        if (mediaRecorder && mediaRecorder.state !== 'inactive') {
        mediaRecorder.stop();
    }
    
    if (speechRecognition) {
        try { speechRecognition.stop(); } catch(e) {}
        speechRecognition = null;
    }
    
    if (peerConnection) {
        peerConnection.close();
        peerConnection = null;
    }
    
    if (localStream) {
        localStream.getTracks().forEach(t => t.stop());
        localStream = null;
    }
}









