import re

with open('src/main/resources/templates/dashboard.html', 'r', encoding='utf-8') as f:
    html = f.read()

# Extract Quick Access block
qa_pattern = re.compile(r'(\s*<!-- QUICK ACCESS -->\s*<div class="card rise qa-head">.*?</div>\s*</div>)', re.DOTALL)
match = qa_pattern.search(html)

if match:
    qa_block = match.group(1)
    # Remove it from the original place
    html = html.replace(qa_block, '')
    
    # Insert it before AI TERMINAL
    ai_term_pos = html.find('<!-- AI TERMINAL + GLOBE -->')
    
    if ai_term_pos != -1:
        # We want to insert the QA block right before <!-- AI TERMINAL + GLOBE -->
        # maintaining proper spacing
        html = html[:ai_term_pos] + qa_block + '\n\n        ' + html[ai_term_pos:]
        
        with open('src/main/resources/templates/dashboard.html', 'w', encoding='utf-8') as f:
            f.write(html)
        print("Successfully reordered dashboard layout.")
    else:
        print("Could not find AI Terminal marker.")
else:
    print("Could not find QA block.")

