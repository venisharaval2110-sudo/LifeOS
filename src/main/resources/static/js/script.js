// ---------------------------------------------------------
// 1. CONFIRM LOGOUT
// ---------------------------------------------------------
function confirmLogout(event) {
    if (!confirm("Are you sure you want to log out?")) {
        event.preventDefault(); // Stop logout if user clicks Cancel
    }
}

// ---------------------------------------------------------
// 2. PANIC PROTOCOL (EMERGENCY KILL SWITCH)
// ---------------------------------------------------------
// LISTENER: Waits for 'Shift' + 'X' (X for Exit)
document.addEventListener('keydown', function(event) {
    
    // Check if Shift is pressed AND the key is 'X' or 'x'
    if (event.shiftKey && (event.key === 'X' || event.key === 'x')) {
        
        console.warn("⚠️ PANIC PROTOCOL INITIATED... REDIRECTING TO SAFETY.");
        
        // Immediate Redirection to Panic Route (Clears Session & Opens Google)
        window.location.href = "/panic";
    }
});