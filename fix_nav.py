import re
import os

matrix_nav_css = '''
.matrix-nav{
  margin-top:10px;
  height:50px;
  padding:5px;
  display:flex;align-items:center;gap:7px;
  border:1px solid #33437277;
  border-radius:15px;
  background:rgba(7,13,28,.80);
  box-shadow:0 10px 35px rgba(0,0,0,.18);
}
.matrix-tab{
  height:38px;
  padding:0 19px;
  border-radius:10px;
  display:flex;align-items:center;gap:8px;
  color:#7885a4;
  font-size:10px;font-weight:800;letter-spacing:.7px;
  background:transparent;border:0;
  transition: 0.2s;
  text-transform: uppercase;
  text-decoration:none;
}
.matrix-tab:hover{color:#fff;background:rgba(255,255,255,.05)}
.matrix-tab.active{
  color:#fff;
  background:linear-gradient(90deg, #7c3aed, #ff2fd0);
  box-shadow:0 0 20px rgba(124,58,237,.3);
}
.matrix-nav{overflow-x:auto}
.matrix-tab{white-space:nowrap;padding:0 13px}
'''

def process_file(path):
    with open(path, 'r', encoding='utf-8') as f:
        content = f.read()

    # 1. Replace topbar css
    content = re.sub(
        r'\.topbar\s*\{\s*height:\s*\d+px;\s*display:\s*flex;\s*align-items:\s*center;\s*gap:\s*\d+px;\s*\}',
        '.topbar {\n  height: 48px;\n  display: flex;\n  align-items: center;\n  gap: 10px;\n}',
        content
    )

    # 2. Remove search CSS (optional but clean)
    content = re.sub(r'\.search\s*\{.*?\}(?=\s*\.grow|\s*\.icon-btn)', '', content, flags=re.DOTALL)
    
    # 3. Replace vault-tabs CSS
    content = re.sub(r'\.vault-tabs\s*\{.*?\}(?=\s*\.vtab)', '', content, flags=re.DOTALL)
    content = re.sub(r'\.vtab\s*\{.*?\}(?=\s*\.vtab:hover)', '', content, flags=re.DOTALL)
    content = re.sub(r'\.vtab:hover\s*\{.*?\}', '', content, flags=re.DOTALL)
    content = re.sub(r'\.vtab\.active\s*\{.*?\}', '', content, flags=re.DOTALL)
    content = re.sub(r'\.vault-tabs\s*\{\s*overflow-x:\s*auto;\s*\}', '', content, flags=re.DOTALL)

    # Inject matrix-nav CSS just before </style> if not already there
    if '.matrix-nav' not in content:
        content = content.replace('</style>', matrix_nav_css + '\n</style>')

    # 4. Remove search label in HTML
    content = re.sub(r'<label class="search">.*?</label>', '', content, flags=re.DOTALL)

    # 5. Convert <nav class="vault-tabs"> to matrix-nav
    content = content.replace('class="vault-tabs"', 'class="matrix-nav reveal" style="animation-delay:.06s"')
    content = content.replace('class="vtab"', 'class="matrix-tab"')
    content = content.replace('class="vtab active"', 'class="matrix-tab active"')

    with open(path, 'w', encoding='utf-8') as f:
        f.write(content)

for file in ['src/main/resources/templates/secrets.html', 'src/main/resources/templates/subs.html', 'src/main/resources/templates/assets.html']:
    process_file(file)
