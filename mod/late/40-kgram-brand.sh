#!/bin/bash
# kgram final branding pass: guarantees app name, package ID, and HTML title are kgram.
set -e
python3 - <<'PY'
import glob, os, re

# 1) Ensure AppName* strings are kgram in all resources
n = 0
for f in glob.glob("TMessagesProj*/src/*/res/values*/strings*.xml"):
    s = open(f, encoding="utf-8").read()
    t = re.sub(r'(<string name="AppName[A-Za-z]*"[^>]*>)[^<]*(</string>)', r'\1kgram\2', s)
    if t != s:
        open(f, "w", encoding="utf-8").write(t)
        n += 1
print("kgram-brand: AppName updated in", n, "strings.xml files")

# 2) Ensure gradle.properties APP_PACKAGE is org.kgram.messenger
gp = "gradle.properties"
if os.path.exists(gp):
    s = open(gp, encoding="utf-8").read()
    t = re.sub(r'^APP_PACKAGE=.*$', 'APP_PACKAGE=org.kgram.messenger', s, count=1, flags=re.M)
    if t != s:
        open(gp, "w", encoding="utf-8").write(t)
        print("kgram-brand: APP_PACKAGE set to org.kgram.messenger")

# 3) Ensure assets/telegyou/index.html displays kgram instead of Telegyou
html = "TMessagesProj/src/main/assets/telegyou/index.html"
if os.path.exists(html):
    s = open(html, encoding="utf-8").read()
    t = s.replace("Telegyou", "kgram").replace("t.me/telegyoumod", "github.com/omar-geography/kgram").replace("t.me/+VvfmgwAyxYM4Njcy", "github.com/omar-geography/kgram")
    if t != s:
        open(html, "w", encoding="utf-8").write(t)
        print("kgram-brand: updated index.html visible brand to kgram")
PY
