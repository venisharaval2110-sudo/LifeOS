import re

file_path = r'c:\Users\Venisha\Downloads\LifeSync\LifeSync\src\main\resources\templates\identity.html'
with open(file_path, 'r', encoding='utf-8') as f:
    content = f.read()

# Split into CSS and HTML/JS
css_end = content.find('</style>')
css = content[:css_end]
html = content[css_end:]

# Replace the specific color hexes and rgbas in CSS to shift from purple/blue to professional yellow/gold/black
replacements = [
    (r'--bg:#020510', '--bg:#080808'),
    (r'--bg2:#060a19', '--bg2:#111111'),
    (r'#02040e', '#050505'),
    (r'#05081a', '#111111'),
    (r'#02040d', '#000000'),
    (r'#0a1638', '#1a1a1a'),
    (r'#1ed6ff', '#ffd700'), # cyan -> gold
    (r'#4e7dff', '#ffcc00'), # blue -> yellow
    (r'#9d4dff', '#d4af37'), # purple -> metallic
    (r'#ff3bac', '#daa520'), # pink -> goldenrod
    (r'#c046ff', '#b8860b'), # magenta -> dark golden
    (r'#5f2cff', '#b8860b'), # aurora1
    (r'#008cff', '#ffd700'), # aurora2
    (r'#e63aff', '#ffcc00'), # aurora3
    (r'rgba\(32,123,255,\.\d+\)', 'rgba(255,215,0,.10)'),
    (r'rgba\(129,53,255,\.\d+\)', 'rgba(218,165,32,.10)'),
    (r'rgba\(211,35,255,\.\d+\)', 'rgba(184,134,11,.08)'),
    (r'#23ccff', '#ffe066'),
    (r'#6c48ff', '#d4af37'),
    (r'#ef4ac0', '#ffd700'),
    (r'#6f47ff', '#b8860b'),
    (r'#23d7ff', '#ffea75'),
    (r'#714dff', '#ffcc00'),
    (r'#ff40c4', '#daa520'),
    (r'rgba\(116,137,255', 'rgba(255,215,0'),
    (r'rgba\(129,76,255', 'rgba(218,165,32'),
    (r'#4c2bbd', '#8b6508'),
    (r'#7a38ed', '#d4af37'),
    (r'#7b48ff', '#d4af37'),
    (r'#c24cff', '#ffd700'),
    (r'#e43bb7', '#ffea75'),
    (r'#9a52ff', '#d4af37'),
    (r'#713dff', '#b8860b'),
    (r'#c03dff', '#ffcc00'),
    (r'#9848ff', '#d4af37'),
    (r'#6f39ff', '#d4af37'),
    (r'#7d49ff', '#ffd700'),
    (r'#16d6ff', '#ffea75'),
    (r'#7043ff', '#d4af37'),
    (r'#743cff', '#d4af37'),
    (r'#a34cff', '#ffd700'),
    (r'rgba\(102,56,255', 'rgba(218,165,32'),
    (r'rgba\(29,186,255', 'rgba(255,215,0'),
    (r'rgba\(151,91,255', 'rgba(255,220,50'),
    (r'rgba\(100,62,255', 'rgba(255,200,0'),
    (r'rgba\(114,67,255', 'rgba(255,190,0'),
    (r'#38e8a0', '#ffd700'),
    (r'#19d7ff', '#ffea75'),
    (r'#a6b8ff', '#fff5cc'),
    (r'#b95bff', '#ffcc00'),
    (r'#7c3cff', '#b8860b'),
    (r'#ad3dff', '#ffd700'),
    (r'#8a4fff', '#d4af37'),
    (r'#7d47ff', '#cc9900'),
    (r'#7c48ff', '#ccaa00'),
    (r'#762cff', '#b8860b'),
    (r'#944eff', '#d4af37'),
    (r'#713eff', '#ccaa00'),
    (r'#b43eff', '#ffd700'),
    (r'#8143ff', '#d4af37'),
    (r'#8e4dff', '#d4af37'),
    (r'#8a62ff', '#d4af37'),
    (r'rgba\(127,65,255', 'rgba(255,215,0'),
    (r'rgba\(174,54,255', 'rgba(218,165,32'),
    (r'rgba\(188,58,255', 'rgba(255,200,0'),
    (r'rgba\(112,67,255', 'rgba(218,165,32'),
    (r'#8050ff', '#d4af37'),
    (r'#cb7dff', '#ffcc00'),
    (r'#a04dff', '#d4af37'),
    (r'#552487', '#332800'),
    (r'#8e52ff', '#ffd700'),
    (r'#8c50ff', '#d4af37'),
    (r'#7a43ff', '#ccaa00'),
    # Darken background panels to black/grey instead of blue/purple
    (r'#0b1228', '#111111'),
    (r'#070d1c', '#080808'),
    (r'rgba\(7,13,28,\.80\)', 'rgba(10,10,10,.80)'),
    (r'#071128', '#111111'),
    (r'#081126', '#0a0a0a'),
    (r'#050a18', '#050505'),
    (r'#060d1d', '#080808'),
    (r'#09142d', '#141414'),
    (r'#050c1d', '#0a0a0a'),
    (r'#050b1d', '#080808'),
    (r'#0a1229', '#151515'),
    (r'#0a152f', '#181818'),
    (r'#070b1b', '#0a0a0a'),
    (r'#12092a', '#111111'),
    (r'#181235', '#1a1a1a'),
    (r'#080b21', '#050505'),
    (r'#130b25', '#111111'),
    (r'rgba\(9,18,43,\.90\)', 'rgba(15,15,15,.90)'),
    (r'rgba\(4,10,24,\.85\)', 'rgba(5,5,5,.85)'),
    (r'rgba\(10,16,35,\.96\)', 'rgba(12,12,12,.96)'),
    (r'rgba\(7,13,31,\.96\)', 'rgba(15,15,15,.96)'),
    (r'rgba\(3,8,19,\.94\)', 'rgba(5,5,5,.94)'),
    # Gray borders instead of blue borders
    (r'#3d4d7b', '#444444'),
    (r'#3c486e', '#333333'),
    (r'#334064', '#333333'),
    (r'#35466e', '#444444'),
    (r'#375087', '#555555'),
    (r'#293558', '#333333'),
    (r'#3b4a6f', '#444444'),
    (r'#33456d', '#333333'),
    (r'#3b4d79', '#444444'),
    (r'#38466d', '#444444'),
    (r'#2f3e63', '#333333'),
    (r'#1c2858', '#111111'),
    (r'#526394', '#555555'),
    (r'#334372', '#444444'),
    (r'rgba\(104,120,255', 'rgba(255,215,0')
]

for pat, repl in replacements:
    css = re.sub(pat, repl, css)

new_content = css + html

with open(file_path, 'w', encoding='utf-8') as f:
    f.write(new_content)

print("Replaced CSS tokens to Yellow Professional Theme.")
