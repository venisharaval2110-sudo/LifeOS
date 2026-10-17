import re

with open('dash_dump.txt', 'r', encoding='utf-8') as f:
    content = f.read()

# Extract SVGs (from <svg style="display:none"> to </svg>)
svg_match = re.search(r'<svg style="display:none">.*?</svg>', content, flags=re.DOTALL)
svg_code = svg_match.group(0) if svg_match else ""

# Extract Sidebar CSS
# We know it starts at .side{... and goes down to .collapse:hover{...}
# Let's just find the block
css_match = re.search(r'(\.side\s*\{.*?\.collapse:hover\s*\{.*?\})', content, flags=re.DOTALL)
css_code = css_match.group(1) if css_match else ""

# Extract Sidebar HTML
html_match = re.search(r'<aside class="side">.*?</aside>', content, flags=re.DOTALL)
html_code = html_match.group(0) if html_match else ""

print("SVG len:", len(svg_code))
print("CSS len:", len(css_code))
print("HTML len:", len(html_code))
