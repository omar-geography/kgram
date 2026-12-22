#!/bin/bash
# Перевод интерфейса мода (английский, украинский). Язык берётся из настроек языка Telegram.
# Словарь: mod/i18n.json  ("русский текст": ["English", "Українська"]). Нет перевода -> остаётся русский.
python3 - <<'PY'
import json, os, re, sys
sys.path.insert(0, "mod")
from _ascii import to_ascii
ROOT = "TMessagesProj/src/main/java/org/telegram/"
d = json.load(open("mod/i18n.json", encoding="utf-8"))
ar_path = "mod/i18n-ar.json"
ar_d = json.load(open(ar_path, encoding="utf-8")) if os.path.exists(ar_path) else {}

def lit(s):
    # Always emit a valid single-line Java string literal (keys may contain \n from dialogue/UI copy).
    s = s.replace('\\', '\\\\').replace('"', '\\"').replace('\n', '\\n').replace('\r', '\\r').replace('\t', '\\t')
    return '"' + to_ascii(s) + '"'

lines = []
for k, (en, uk) in d.items():
    lines.append("        put(%s, %s, %s);" % (lit(k), lit(en), lit(uk)))
ar_lines = []
for k, ar in ar_d.items():
    ar_lines.append("        putAr(%s, %s);" % (lit(k), lit(ar)))
java = """package org.telegram.messenger;

import java.util.HashMap;
import java.util.Locale;

/** kgram: перевод интерфейса мода (RU/EN/UK/AR). Создаётся скриптом mod/late/20-i18n.sh из mod/i18n.json и mod/i18n-ar.json. */
public class TelegyouLang {

    private static final HashMap<String, String[]> MAP = new HashMap<>();
    private static final HashMap<String, String> AR_MAP = new HashMap<>();

    private static void put(String ru, String en, String uk) {
        MAP.put(ru, new String[]{en, uk});
    }

    private static void putAr(String ru, String ar) {
        AR_MAP.put(ru, ar);
    }

    static {
%s
%s
    }

    /** 0 = русский, 1 = английский, 2 = украинский, 3 = арабский. */
    private static int lastLang = -1;

    public static int lang() {
        int l = lang0();
        if (l != lastLang) {
            boolean changed = lastLang != -1;
            lastLang = l;
            if (changed) {
                try {
                    if (MessagesController.getGlobalNotificationsSettings().getBoolean("pushService", true))
                    NotificationsService.send(ApplicationLoader.applicationContext, NotificationsService.ACT_REFRESH);
                } catch (Throwable ignored) {
                }
            }
        }
        return l;
    }

    private static int lang0() {
        String own = TelegyouTranslate.code();
        if (own.length() > 0) {
            if ("ru".equals(own)) return 0;
            if ("uk".equals(own)) return 2;
            if (own.startsWith("ar")) return 3;
            return 1;
        }
        String s = null;
        try {
            LocaleController.LocaleInfo li = LocaleController.getInstance().getCurrentLocaleInfo();
            if (li != null) {
                s = li.pluralLangCode != null && li.pluralLangCode.length() > 0 ? li.pluralLangCode : li.shortName;
            }
        } catch (Throwable ignored) {
        }
        if (s == null || s.length() == 0) {
            s = Locale.getDefault().getLanguage();
        }
        s = s.toLowerCase(Locale.ROOT);
        if (s.startsWith("ru") || s.startsWith("be") || s.startsWith("kk")) {
            return 0;
        }
        if (s.startsWith("uk")) {
            return 2;
        }
        if (s.startsWith("ar")) {
            return 3;
        }
        return 1;
    }

    private static String activeCode() {
        String own = TelegyouTranslate.code();
        if (own.length() > 0) {
            return own;
        }
        try {
            LocaleController.LocaleInfo li = LocaleController.getInstance().getCurrentLocaleInfo();
            if (li != null) {
                String value = li.shortName;
                if (li.pluralLangCode != null && li.pluralLangCode.length() > 0) {
                    value = li.pluralLangCode;
                }
                if (value != null && value.length() > 0) {
                    return value.replace('_', '-');
                }
            }
        } catch (Throwable ignored) {
        }
        return Locale.getDefault().toLanguageTag();
    }

    /** Есть ли готовый ручной перевод. */
    public static boolean builtIn(String code, String ru) {
        if (code == null) {
            return false;
        }
        String base = code.toLowerCase(Locale.ROOT).split("[-_]")[0];
        if ("ar".equals(base)) {
            return AR_MAP.containsKey(ru);
        }
        return ("en".equals(base) || "uk".equals(base)) && MAP.containsKey(ru);
    }

    private static String brand(String s) {
        return s == null || s.indexOf("Telegyou") < 0 ? s : s.replace("Telegyou", "kgram");
    }

    public static String t(String ru) {
        if (ru == null) {
            return null;
        }
        int l = lang();
        if (l == 0) {
            return brand(ru);
        }
        if (l == 3) {
            String ar = AR_MAP.get(ru);
            if (ar != null) {
                return brand(ar);
            }
        }
        String[] v = MAP.get(ru);
        String target = activeCode();
        if (target.length() > 0 && !builtIn(target, ru)) {
            String x = TelegyouTranslate.cached(target, ru);
            if (x != null) {
                return brand(x);
            }
            // Locale metadata sometimes uses underscores while Telegram's
            // translation API keeps the requested BCP-47 code with hyphens.
            String normalized = target.replace('-', '_');
            if (!normalized.equals(target)) {
                x = TelegyouTranslate.cached(normalized, ru);
                if (x != null) {
                    return brand(x);
                }
            }
        }
        if (l == 3) {
            return brand(v == null ? ru : v[0]);
        }
        return brand(v == null ? ru : v[l - 1]);
    }
}
""" % ("\n".join(lines), "\n".join(ar_lines))
open(ROOT + "messenger/TelegyouLang.java", "w", encoding="ascii").write(to_ascii(java))

INC = lambda f: f.startswith("Telegyou") and f not in ("TelegyouLang.java", "TelegyouIcons.java") or f in (
    "EditHistory.java", "GhostMode.java", "NotificationsService.java", "SettingsActivity.java",
    "ChatActivity.java", "AlertsCreator.java", "BadgeManager.java")
lit_re = re.compile(r'"((?:[^"\\\n]|\\.)*)"')
dec = lambda v: re.sub(r'\\u([0-9a-fA-F]{4})', lambda m: chr(int(m.group(1), 16)), v)
total = 0
for dp, dn, fn in os.walk(ROOT):
    for f in fn:
        if not f.endswith(".java") or not INC(f):
            continue
        p = os.path.join(dp, f)
        s = open(p, encoding="utf-8").read()
        out, last, n = [], 0, 0
        for m in lit_re.finditer(s):
            key = dec(m.group(1))
            # Wrap every Russian user-facing string, not only the hand-curated
            # dictionary: TelegyouTranslate supplies cached Telegram translations
            # for the remaining languages and newly added UI copy.
            if key not in d and (not re.search(r"[А-Яа-яЁё]", key) or key.lstrip().startswith("{\"")):
                continue
            before = s[max(0, m.start() - 40):m.start()]
            line_start = s.rfind("\n", 0, m.start()) + 1
            line = s[line_start:m.start()]
            if before.endswith("TelegyouLang.t(") or re.search(r"\bcase\s*$", before) or re.search(r"static final String \w+\s*=\s*$", line):
                continue
            out.append(s[last:m.start()])
            out.append("org.telegram.messenger.TelegyouLang.t(" + m.group(0) + ")")
            last = m.end()
            n += 1
        if n:
            out.append(s[last:])
            open(p, "w", encoding="utf-8").write("".join(out))
            total += n
print("i18n: переведено строк в коде:", total, "| слов в словаре:", len(d))

# Опциональный автоперевод: использует только штатный Telegram TranslateController.
p = ROOT + "ui/ChatActivity.java"
s = open(p, encoding="utf-8").read()
a = "        dialog_id_Long = dialog_id;\\n"
if "TelegyouTranslate.maybeAutoTranslate" not in s and s.count(a) == 1:
    s = s.replace(a, a + "        org.telegram.messenger.TelegyouTranslate.maybeAutoTranslate(currentAccount, dialog_id); // telegyou:autotranslate\\n", 1)
    open(p, "w", encoding="utf-8").write(s)
PY
