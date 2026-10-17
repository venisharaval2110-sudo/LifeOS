
        // --- 1. MOUSE TRACKING DOT GRID & AURORA EFFECT ---
        document.addEventListener('mousemove', (e) => {
            document.body.style.setProperty('--mouse-x', `${e.clientX}px`);
            document.body.style.setProperty('--mouse-y', `${e.clientY}px`);
        });

        // --- 2. GSAP ENTRANCE ANIMATIONS & SMART TEXTAREA RESIZE ---
        document.addEventListener("DOMContentLoaded", () => {
            gsap.fromTo("#terminalHeader", { opacity: 0, y: -20 }, { opacity: 1, y: 0, duration: 0.8, ease: "power3.out" });
            gsap.fromTo(".history-panel", { opacity: 0, x: -30 }, { opacity: 1, x: 0, duration: 0.8, ease: "power3.out" });
            gsap.fromTo("#promptBox", { opacity: 0, y: 30 }, { opacity: 1, y: 0, duration: 0.8, delay: 0.2, ease: "power3.out" });
              
            const textarea = document.getElementById('promptInput');
            const promptBox = document.getElementById('promptBox');
            if(textarea && promptBox) {
                textarea.addEventListener('input', function() {
                    this.style.height = '24px';
                    let newHeight = this.scrollHeight < 200 ? this.scrollHeight : 200;
                    this.style.height = newHeight + 'px';
                    
                    if (newHeight > 40) {
                        promptBox.style.borderRadius = '20px';
                    } else {
                        promptBox.style.borderRadius = '40px';
                    }
                });
            }
        });

        // --- 3. TOGGLE WORKSPACE HISTORY PANEL ---
        function toggleHistoryPanel() {
            const panel = document.getElementById('historyPanel');
            const openBtn = document.getElementById('openWorkspaceBtn');
            
            panel.classList.toggle('collapsed');
            
            if (panel.classList.contains('collapsed')) {
                openBtn.style.display = 'flex';
            } else {
                openBtn.style.display = 'none';
            }
        }

        // --- 4. FULLY FUNCTIONAL MICROPHONE INTEGRATION ---
        let recognition;
        let isRecording = false;

        // Voice logic moved to livevoice.js
        
        // --- 5. VAULT CONSENT TOGGLE LOGIC ---
        const aiConsentToggle = document.getElementById('aiConsentToggle');
        const slider = document.getElementById('consentSlider');
        const dot = document.getElementById('consentDot');
        
        aiConsentToggle.addEventListener('change', function(e) {
            if (this.checked) {
                // Browser just checked it. Revert it immediately to wait for verification
                this.checked = false;
                
                // Show modal
                document.getElementById('vaultUnlockModal').style.display = 'flex';
                document.getElementById('vaultUnlockPin').value = '';
                document.getElementById('vaultUnlockError').style.display = 'none';
                document.getElementById('vaultUnlockPin').focus();
            } else {
                // User wants to turn it OFF
                updateToggleUI(false);
            }
        });

        function updateToggleUI(isChecked) {
            if(isChecked) {
                slider.style.backgroundColor = "var(--accent-primary)";
                dot.style.transform = "translateX(20px)";
            } else {
                slider.style.backgroundColor = "#333";
                dot.style.transform = "translateX(0)";
            }
        }

        function closeVaultModal() {
            document.getElementById('vaultUnlockModal').style.display = 'none';
        }

        async function verifyVaultPin() {
            const pin = document.getElementById('vaultUnlockPin').value;
            try {
                const res = await fetch('/api/vault/verify-password', {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify({ password: pin })
                });
                
                if (!res.ok) {
                    throw new Error("Server returned " + res.status);
                }
                
                const data = await res.json();
                if (data.success) {
                    aiConsentToggle.checked = true;
                    updateToggleUI(true);
                    closeVaultModal();
                } else {
                    document.getElementById('vaultUnlockError').style.display = 'block';
                }
            } catch (e) {
                console.error(e);
                alert("Network error. Please try again.");
            }
        }

        // --- 6. CHAT ENGINE & HISTORY MANAGEMENT ---
        const chatBox = document.getElementById('chatBox');
        const promptInput = document.getElementById('promptInput');
        const sendBtn = document.getElementById('sendBtn');
        const sessionListUI = document.getElementById('sessionList');
        const typingIndicator = document.getElementById('typingIndicator');
        const fileAttachment = document.getElementById('fileAttachment');

        let chatSessions = JSON.parse(localStorage.getItem('lifeos_sessions')) || [];
        let currentSessionId = localStorage.getItem('lifeos_current_session') || null;

        const defaultGreeting = `
            <div class="message ai">
                <div class="msg-icon"><i class="fa-solid fa-robot"></i></div>
                <div class="msg-content-wrapper">
                    <div class="msg-content">SYSTEM ONLINE. I am LifeOS Intelligence v2.0.<br>Ready to execute workflows, analyze data, and assist you, Operator.</div>
                </div>
            </div>`;

        window.onload = () => {
            // Sweep away any empty chat sessions from previous visits to keep history clean
            chatSessions = chatSessions.filter(s => {
                const tempDiv = document.createElement('div');
                tempDiv.innerHTML = s.html;
                return tempDiv.querySelectorAll('.message.user').length > 0;
            });
            saveGlobalState();
            
            // ALWAYS default to a fresh new chat when entering the page
            createNewSession();
        };

        let attachedFileContent = null;
          let attachedImageBase64 = null;
        let attachedFileName = null;

        function triggerFileInput() { fileAttachment.click(); }

                async function handleFileSelected(event) {
            const file = event.target.files[0];
            if (!file) return;

            attachedFileName = file.name;
            if (file.type.startsWith('image/')) {
                promptInput.placeholder = "Processing image...";
                const reader = new FileReader();
                reader.onload = function(e) {
                    attachedImageBase64 = e.target.result;
                    promptInput.placeholder = '[ATTACHED IMAGE: ' + attachedFileName + '] Enter prompt...';
                };
                reader.readAsDataURL(file);
            } else {
                promptInput.placeholder = "Extracting document text... please wait.";
                const reader = new FileReader();
                reader.onload = function(e) {
                    attachedFileContent = e.target.result;
                    promptInput.placeholder = '[ATTACHED DOC: ' + attachedFileName + '] Enter prompt...';
                };
                reader.readAsText(file);
            }
            event.target.value = ''; 
        }

        function createNewSession() {
            const newId = 'session_' + Date.now();
            const newSession = { id: newId, title: "New Workspace", html: defaultGreeting, updatedAt: Date.now() };
            chatSessions.unshift(newSession);
            currentSessionId = newId;
            saveGlobalState(); loadSession(newId); renderSessionList();
        }

        function loadSession(id) {
            currentSessionId = id;
            const session = chatSessions.find(s => s.id === id);
            if (session) {
                chatBox.innerHTML = session.html;
                const lingeringInd = chatBox.querySelectorAll('.dynamic-typing');
                lingeringInd.forEach(ind => ind.remove());
                chatBox.scrollTop = chatBox.scrollHeight;
                localStorage.setItem('lifeos_current_session', id);
            }
            renderSessionList();
        }

        function deleteSession(event, id) {
            event.stopPropagation();
            if(!confirm("Are you sure you want to delete this workspace?")) return;
            
            chatSessions = chatSessions.filter(s => s.id !== id);
            if(chatSessions.length === 0) {
                createNewSession();
            } else {
                if(currentSessionId === id) {
                    loadSession(chatSessions[0].id);
                } else {
                    renderSessionList();
                    saveGlobalState();
                }
            }
        }

        function saveCurrentSessionState() {
            const ind = chatBox.querySelector('.dynamic-typing');
            if (ind) ind.remove();
            const session = chatSessions.find(s => s.id === currentSessionId);
            if (session) {
                session.html = chatBox.innerHTML;
                
                const firstUserMsg = chatBox.querySelector('.message.user .msg-content');
                if (firstUserMsg && session.title === "New Workspace") {
                    let text = firstUserMsg.innerText;
                    session.title = text.length > 20 ? text.substring(0, 20) + "..." : text;
                }

                session.updatedAt = Date.now();
                saveGlobalState(); renderSessionList();
            }
        }

        function saveGlobalState() {
            chatSessions.sort((a, b) => b.updatedAt - a.updatedAt);
            localStorage.setItem('lifeos_sessions', JSON.stringify(chatSessions));
        }

        function renderSessionList() {
            sessionListUI.innerHTML = '';
            chatSessions.forEach(session => {
                const li = document.createElement('li');
                li.className = `session-item ${session.id === currentSessionId ? 'active' : ''}`;
                li.onclick = () => loadSession(session.id);
                li.innerHTML = `
                    <span class="session-title"><i class="fa-solid fa-layer-group" style="margin-right: 8px; color: var(--text-muted);"></i> ${session.title}</span>
                    <button class="btn-delete-session" onclick="deleteSession(event, '${session.id}')" title="Delete Workspace"><i class="fa-solid fa-trash"></i></button>
                `;
                sessionListUI.appendChild(li);
            });
        }

        function handleEnter(e) { 
            if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                transmitCommand(); 
            }
        }

                function editPrompt(id) {
            const el = document.getElementById(id);
            if (el) {
                const promptInput = document.getElementById('promptInput');
                promptInput.value = el.innerText;
                promptInput.focus();
                promptInput.style.height = 'auto';
                promptInput.style.height = promptInput.scrollHeight + 'px';
            }
        }
        function copyText(elementId, btnElement) {
            const textToCopy = document.getElementById(elementId).innerText;
            navigator.clipboard.writeText(textToCopy).then(() => {
                const originalHtml = btnElement.innerHTML;
                btnElement.innerHTML = '<i class="fa-solid fa-check"></i> Copied!';
                btnElement.style.color = 'var(--accent-secondary)';
                setTimeout(() => { 
                    btnElement.innerHTML = originalHtml; 
                    btnElement.style.color = 'var(--text-muted)';
                }, 2000);
            });
        }

        function exportToExcel(elementId) {
            const text = document.getElementById(elementId).innerText;
            const rows = text.split('\n').map(row => [row]);
            const ws = XLSX.utils.aoa_to_sheet(rows);
            const wb = XLSX.utils.book_new();
            XLSX.utils.book_append_sheet(wb, ws, "Nexus_Export");
            XLSX.writeFile(wb, "Nexus_Analysis.xlsx");
        }

        function exportToWord(elementId) {
            const text = document.getElementById(elementId).innerText;
            const blob = new Blob(['\ufeff', text], { type: 'application/msword' });
            const url = URL.createObjectURL(blob);
            const downloadLink = document.createElement("a");
            downloadLink.href = url;
            downloadLink.download = 'Nexus_Document.doc';
            document.body.appendChild(downloadLink);
            downloadLink.click();
            document.body.removeChild(downloadLink);
        }

                  function stopAssistantSpeech() {
              if (typeof audioElement !== 'undefined' && !audioElement.paused) {
                  audioElement.pause();
                  audioElement.currentTime = 0;
              }
              const stopBtn = document.getElementById('stopSpeakingButton');
              if (stopBtn) stopBtn.style.display = 'none';
          }
          
          function appendMessage(sender, text, shouldSave = true) {
            const msgDiv = document.createElement('div');
            msgDiv.className = `message ${sender}`;
            const iconHTML = sender === 'user' ? `<div class="msg-icon"><i class="fa-solid fa-user"></i></div>` : `<div class="msg-icon"><i class="fa-solid fa-robot"></i></div>`;
                        let parsedText = text.replace(/\[([^\]]+)\]\(([^)]+)\)/g, function(match, label, url) {
                let finalUrl = url.replace('sandbox:/', '/');
                return '<a href="' + finalUrl + '" target="_blank" download style="display:inline-block; padding:8px 15px; background:#8B5CF6; color:white; border-radius:8px; text-decoration:none; margin-top:10px;">' + label + '</a>';
            });
            const formattedText = parsedText.replace(/\n/g, '<br>');
            const messageId = 'msg-' + Date.now() + Math.floor(Math.random() * 1000);
            
                        let actionHTML = '';
            if (sender === 'ai') {
                actionHTML = `
                <div class="action-toolbar">
                    <button class="btn-action" onclick="copyText('${messageId}', this)" title="Copy to clipboard"><i class="fa-regular fa-copy"></i> Copy</button>
                    <button class="btn-action" onclick="exportToExcel('${messageId}')" title="Export to Excel"><i class="fa-solid fa-file-excel"></i> Excel</button>
                    <button class="btn-action" onclick="exportToWord('${messageId}')" title="Export to Word"><i class="fa-solid fa-file-word"></i> Word</button>
                </div>`;
            } else if (sender === 'user') {
                actionHTML = `
                <div class="action-toolbar" style="justify-content: flex-end;">
                    <button class="btn-action" onclick="editPrompt('${messageId}')" title="Edit prompt"><i class="fa-solid fa-pen"></i> Edit</button>
                    <button class="btn-action" onclick="copyText('${messageId}', this)" title="Copy prompt"><i class="fa-regular fa-copy"></i> Copy</button>
                </div>`;
            }
            msgDiv.innerHTML = `${iconHTML}<div class="msg-content-wrapper"><div class="msg-content" id="${messageId}">${formattedText}</div>${actionHTML}</div>`;
            chatBox.appendChild(msgDiv);
            setTimeout(() => { chatBox.scrollTop = chatBox.scrollHeight; }, 50);
            if (shouldSave) saveCurrentSessionState();
        }

                async function transmitCommand() {
            const text = promptInput.value.trim();
            const selectedMode = document.getElementById('aiMode').value;
            const hasConsent = document.getElementById('aiConsentToggle').checked;
            const wantsVoice = window.voiceReplyExpected;
            window.voiceReplyExpected = false;
            
            if (!text && !attachedFileContent && !attachedImageBase64) return;

            appendMessage('user', text || "Analyze attached file.");
            
            let aiPayload = text || "Analyze this file.";

            promptInput.value = '';
            promptInput.style.height = '24px';
            document.getElementById('promptBox').style.borderRadius = '40px';
            
            promptInput.disabled = true;
            sendBtn.disabled = true;
            
            const dynamicInd = document.createElement('div');
            dynamicInd.className = 'message ai dynamic-typing';
            dynamicInd.innerHTML = '<div class="msg-icon"><i class="fa-solid fa-robot"></i></div><div class="msg-content-wrapper"><div class="msg-content" style="color: var(--text-muted); display:flex; align-items:center; gap:8px;"><i class="fa-solid fa-circle-notch fa-spin"></i> <span>Thinking...</span></div></div>';
            chatBox.appendChild(dynamicInd);
            setTimeout(() => { chatBox.scrollTop = chatBox.scrollHeight; }, 50);

            try {
                let endpoint = '/api/nexus/chat';
                let bodyData = { 
                    prompt: aiPayload, 
                    mode: selectedMode, 
                    sessionId: currentSessionId,
                    vaultAccessGranted: hasConsent,
                    voiceReply: wantsVoice ? 'true' : 'false' 
                };

                if (aiPayload.startsWith('/imagine ')) {
                    endpoint = '/api/nexus/imagine';
                    bodyData.prompt = aiPayload.replace('/imagine ', '');
                } else if (typeof attachedImageBase64 !== "undefined" && attachedImageBase64 !== null) {
                    endpoint = '/api/nexus/vision';
                    bodyData.image = attachedImageBase64;
                }

                const response = await fetch(endpoint, {
                    method: 'POST',
                    headers: { 'Content-Type': 'application/json' },
                    body: JSON.stringify(bodyData)
                });

                const data = await response.json();
                                if (response.ok) {
                    appendMessage('ai', data.response);
                    if (data.audioBase64) {
                        const byteCharacters = atob(data.audioBase64);
                        const byteNumbers = new Array(byteCharacters.length);
                        for (let i = 0; i < byteCharacters.length; i++) {
                            byteNumbers[i] = byteCharacters.charCodeAt(i);
                        }
                        const byteArray = new Uint8Array(byteNumbers);
                        const blob = new Blob([byteArray], { type: data.mimeType || 'audio/mpeg' });
                        if (typeof audioElement !== 'undefined') {
                            audioElement.src = URL.createObjectURL(blob);
                            audioElement.play();
                            document.getElementById('stopSpeakingButton').style.display = 'inline-flex';
                            audioElement.onended = () => { document.getElementById('stopSpeakingButton').style.display = 'none'; };
                        } else {
                            const ae = new Audio();
                            ae.src = URL.createObjectURL(blob);
                            ae.play();
                            window.audioElement = ae;
                            document.getElementById('stopSpeakingButton').style.display = 'inline-flex';
                            ae.onended = () => { document.getElementById('stopSpeakingButton').style.display = 'none'; };
                        }
                    }
                }
                else appendMessage('ai', '[SYSTEM ERROR]: ' + data.error);
                        } catch (error) {
                appendMessage('ai', '[CONNECTION FAILURE]: Unable to reach Engine.');
            } finally {
                const dynamicInd = document.querySelector('.dynamic-typing');
                if (dynamicInd) dynamicInd.remove();
                promptInput.disabled = false;
                sendBtn.disabled = false;
                promptInput.focus();
            }
        }
        
        document.addEventListener('DOMContentLoaded', () => {
            const pendingPrompt = sessionStorage.getItem('pendingAiPrompt');
            if (pendingPrompt) {
                const pInput = document.getElementById('promptInput');
                if(pInput) {
                    pInput.value = pendingPrompt;
                }
                sessionStorage.removeItem('pendingAiPrompt');
                
                const pendingFileName = sessionStorage.getItem('pendingAiFileName');
                const pendingFileContent = sessionStorage.getItem('pendingAiFileContent');
                if (pendingFileName && pendingFileContent) {
                    window.attachedFileName = pendingFileName;
                    window.attachedFileContent = pendingFileContent;
                    if(pInput) {
                        pInput.placeholder = "File attached: " + pendingFileName;
                    }
                    sessionStorage.removeItem('pendingAiFileName');
                    sessionStorage.removeItem('pendingAiFileContent');
                }
            }
        });
    
