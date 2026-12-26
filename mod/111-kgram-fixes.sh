#!/bin/bash
# kgram fixes:
# 1) BadgeManager.decorateUser checks GitHub badges.json (users/bots) first, refreshes UI after fetch, and tries `badges` branch for images.
# 2) Deleted messages: proper ImageSpan width measurement, theme-aware tinting for SVG delete icon, dynamic TelegyouLang labels.
# 3) Edited messages: inline before/after preview in MessageObject.generateLayout + forced "edited" flag in ChatMessageCell across private chats, groups, and channels.
# 4) WebView/HTML Russian caption fallback -> Arabic.
set -e
python3 - <<'PY'
import re
import sys
from pathlib import Path

sys.path.insert(0, "mod")
from _ascii import to_ascii

base = Path("TMessagesProj/src/main/java/org/telegram")

# =====================================================================
# 1) BadgeManager.java: GitHub badges.json priority + image branch + UI refresh
# =====================================================================
bm_path = base / "messenger/BadgeManager.java"
if bm_path.exists():
    s = bm_path.read_text(encoding="utf-8")

    # Replace decorateUser so non-bot users check GitHub badges.json via decorate()
    # and bots check botUsers first before falling back to entityBadge().
    dec_user_re = re.compile(r"(?ms)^    public static String decorateUser\(org\.telegram\.tgnet\.TLRPC\.User user, String title\) \{.*?^    \}")
    new_dec_user = '''    public static String decorateUser(org.telegram.tgnet.TLRPC.User user, String title) { // kgram:fix-decorate-user
        if (user == null || title == null || title.isEmpty() || isAlreadyDecorated(title)) {
            return title;
        }
        try {
            if (!user.bot) {
                return decorate(user.id, title);
            }
            ensureLoaded();
            String username = user.username == null ? "" : user.username.toLowerCase(java.util.Locale.ROOT);
            String badge = botUsers.get(username);
            if (badge == null) {
                badge = entityBadge(username);
            }
            if (badge == null) {
                return title;
            }
            String icon = icons.get(badge);
            if (icon == null || icon.isEmpty()) {
                return title;
            }
            boolean hasImage = (images.containsKey(badge) || svgImages.containsKey(badge)) && bitmapOf(badge) != null;
            return title + formatBadgeSuffix(badge, icon, hasImage);
        } catch (Throwable ignored) {
            return title;
        }
    }'''
    s, n = dec_user_re.subn(new_dec_user, s, count=1)
    if n == 1:
        print("kgram-fix: BadgeManager.decorateUser updated")
    else:
        print("WARNING kgram-fix: BadgeManager.decorateUser anchor not found")

    # Ensure decorateChat checks GitHub channels map even when entityBadge is unavailable
    old_ch_line = "String badge = entityBadge(un);\n            if (badge == null) badge = channels.get(un.toLowerCase());"
    new_ch_line = "String badge = channels.get(un.toLowerCase());\n            if (badge == null) badge = entityBadge(un);"
    if old_ch_line in s:
        s = s.replace(old_ch_line, new_ch_line, 1)
        print("kgram-fix: BadgeManager.decorateChat checks GitHub channels first")

    # Make refreshAsync() try the `badges` branch base URL for images and notify UI after fetch
    old_img_dl = """                        for (Map.Entry<String, String> e : images.entrySet()) {
                            if (download(BASE_URL + e.getValue(), imageFile(e.getKey()))) {
                                synchronized (bitmaps) { bitmaps.remove(e.getKey()); }
                            }
                        }
                        for (Map.Entry<String, String> e : svgImages.entrySet()) {
                            if (download(BASE_URL + e.getValue(), svgFile(e.getKey()))) {
                                synchronized (bitmaps) { bitmaps.remove(e.getKey()); }
                            }
                        }"""
    new_img_dl = """                        notifyBadgesChanged();
                        String badgesBase = org.telegram.ui.TelegyouBadgeAdmin.RAW_URL.replace("badges.json", "");
                        boolean anyImg = false;
                        for (Map.Entry<String, String> e : images.entrySet()) {
                            String val = e.getValue();
                            boolean got = val.startsWith("http")
                                    ? download(val, imageFile(e.getKey()))
                                    : (download(badgesBase + val, imageFile(e.getKey())) || download(BASE_URL + val, imageFile(e.getKey())));
                            if (got) {
                                synchronized (bitmaps) { bitmaps.remove(e.getKey()); }
                                anyImg = true;
                            }
                        }
                        for (Map.Entry<String, String> e : svgImages.entrySet()) {
                            String val = e.getValue();
                            boolean got = val.startsWith("http")
                                    ? download(val, svgFile(e.getKey()))
                                    : (download(badgesBase + val, svgFile(e.getKey())) || download(BASE_URL + val, svgFile(e.getKey())));
                            if (got) {
                                synchronized (bitmaps) { bitmaps.remove(e.getKey()); }
                                anyImg = true;
                            }
                        }
                        if (anyImg) {
                            notifyBadgesChanged();
                        }"""
    if old_img_dl in s:
        s = s.replace(old_img_dl, new_img_dl, 1)
        print("kgram-fix: BadgeManager.refreshAsync tries badges branch & notifies UI")
    else:
        print("WARNING kgram-fix: BadgeManager.refreshAsync image loop anchor not found")

    bm_path.write_text(to_ascii(s), encoding="ascii")

# =====================================================================
# 2) TelegyouStyle.java: Dynamic TelegyouLang translation + theme-aware SVG tint
# =====================================================================
style_path = base / "messenger/TelegyouStyle.java"
if style_path.exists():
    s = style_path.read_text(encoding="utf-8")
    # Update label(), labelName(), labelNames(), dimName(), dimNames() to translate dynamically
    s = re.sub(
        r"(?ms)^    public static String label\(\) \{\s*return LABEL_TEXT\[labelStyle\(\)\];\s*\}",
        "    public static String label() {\n        String v = LABEL_TEXT[labelStyle()];\n        return v.length() == 0 ? v : TelegyouLang.t(v);\n    }",
        s,
        count=1,
    )
    s = re.sub(
        r"(?ms)^    public static String labelName\(\) \{\s*return LABEL_NAMES\[labelStyle\(\)\];\s*\}",
        "    public static String labelName() {\n        return TelegyouLang.t(LABEL_NAMES[labelStyle()]);\n    }",
        s,
        count=1,
    )
    s = re.sub(
        r"(?ms)^    public static String\[\] labelNames\(\) \{\s*return LABEL_NAMES\.clone\(\);\s*\}",
        """    public static String[] labelNames() {
        String[] out = new String[LABEL_NAMES.length];
        for (int i = 0; i < LABEL_NAMES.length; i++) {
            out[i] = TelegyouLang.t(LABEL_NAMES[i]);
        }
        return out;
    }""",
        s,
        count=1,
    )
    s = re.sub(
        r"(?ms)^    public static String dimName\(\) \{\s*return DIM_NAMES\[dimLevel\(\)\];\s*\}",
        "    public static String dimName() {\n        return TelegyouLang.t(DIM_NAMES[dimLevel()]);\n    }",
        s,
        count=1,
    )
    s = re.sub(
        r"(?ms)^    public static String\[\] dimNames\(\) \{\s*return DIM_NAMES\.clone\(\);\s*\}",
        """    public static String[] dimNames() {
        String[] out = new String[DIM_NAMES.length];
        for (int i = 0; i < DIM_NAMES.length; i++) {
            out[i] = TelegyouLang.t(DIM_NAMES[i]);
        }
        return out;
    }""",
        s,
        count=1,
    )
    # Tint the SVG drawable with Theme.chat_timePaint color so it's visible on both light & dark themes
    old_bounds = "icon.setBounds(0, 0, size, size);"
    new_bounds = """icon.setBounds(0, 0, size, size);
            try {
                if (org.telegram.ui.ActionBar.Theme.chat_timePaint != null) {
                    icon.setColorFilter(new android.graphics.PorterDuffColorFilter(
                            org.telegram.ui.ActionBar.Theme.chat_timePaint.getColor(),
                            android.graphics.PorterDuff.Mode.SRC_IN));
                }
            } catch (Throwable ignoredTint) {}"""
    if old_bounds in s and "ignoredTint" not in s:
        s = s.replace(old_bounds, new_bounds, 1)
    style_path.write_text(to_ascii(s), encoding="ascii")
    print("kgram-fix: TelegyouStyle updated")

# =====================================================================
# 3) ChatMessageCell.java: proper ImageSpan width + force edited flag when EditHistory.has()
# =====================================================================
cmc_path = base / "ui/Cells/ChatMessageCell.java"
if cmc_path.exists():
    s = cmc_path.read_text(encoding="utf-8")

    # Measure Spanned time string width properly so deleted SVG icon is never clipped
    old_measure = "timeTextWidth = timeWidth = (int) Math.ceil(Theme.chat_timePaint.measureText(currentTimeString, 0, currentTimeString == null ? 0 : currentTimeString.length()));"
    new_measure = """if (currentTimeString instanceof android.text.Spanned) {
            timeTextWidth = timeWidth = (int) Math.ceil(android.text.Layout.getDesiredWidth(currentTimeString, Theme.chat_timePaint));
        } else {
            timeTextWidth = timeWidth = (int) Math.ceil(Theme.chat_timePaint.measureText(currentTimeString, 0, currentTimeString == null ? 0 : currentTimeString.length()));
        }"""
    if old_measure in s and "Layout.getDesiredWidth(currentTimeString" not in s:
        s = s.replace(old_measure, new_measure, 1)
        print("kgram-fix: ChatMessageCell timeTextWidth measures ImageSpan properly")

    # Ensure messages with recorded edit history always show the "edited" word
    old_edited = "edited = (messageObject.messageOwner.flags & TLRPC.MESSAGE_FLAG_EDITED) != 0 || messageObject.isEditing();"
    new_edited = "edited = (messageObject.messageOwner.flags & TLRPC.MESSAGE_FLAG_EDITED) != 0 || messageObject.isEditing() || org.telegram.messenger.EditHistory.has(messageObject.getDialogId(), messageObject.getId());"
    if old_edited in s:
        s = s.replace(old_edited, new_edited, 1)
        print("kgram-fix: ChatMessageCell shows edited label for messages in EditHistory")

    cmc_path.write_text(s, encoding="utf-8")

# =====================================================================
# 4) EditHistory.java: fast cached previousText() + invalidate on record/clear
# =====================================================================
eh_path = base / "messenger/EditHistory.java"
if eh_path.exists():
    s = eh_path.read_text(encoding="utf-8")
    if "previousText(" not in s:
        cache_fields = """    private static final java.util.concurrent.ConcurrentHashMap<String, String> prevCache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final String NO_PREV = "\\u0000";

    public static String previousText(long dialogId, int msgId) {
        try {
            String k = key(dialogId, msgId);
            String cached = prevCache.get(k);
            if (cached != null) {
                return NO_PREV.equals(cached) ? null : cached;
            }
            String raw = prefs().getString(k, null);
            if (raw == null || raw.isEmpty()) {
                prevCache.put(k, NO_PREV);
                return null;
            }
            JSONArray arr = new JSONArray(raw);
            if (arr.length() < 2) {
                prevCache.put(k, NO_PREV);
                return null;
            }
            String prev = arr.getJSONObject(arr.length() - 2).optString("t", "");
            prevCache.put(k, prev);
            return prev;
        } catch (Throwable ignored) {
            return null;
        }
    }

"""
        anchor = "    public static boolean has(long dialogId, int msgId) {"
        if s.count(anchor) == 1:
            s = s.replace(anchor, cache_fields + anchor, 1)
        rec_anchor = 'prefs().edit().putString(k, arr.toString()).apply();'
        if s.count(rec_anchor) == 1:
            s = s.replace(rec_anchor, rec_anchor + "\n            prevCache.remove(k);", 1)
        clr_anchor = 'prefs().edit().clear().apply();'
        if clr_anchor in s:
            s = s.replace(clr_anchor, clr_anchor + "\n            prevCache.clear();")
        # Wrap EditHistory dialog/version labels with TelegyouLang.t() if not yet wrapped
        for ru in (
            "История изменений",
            "Прежние версии этого сообщения не сохранены: оно было изменено до того, как kgram его увидел.",
            "Закрыть",
            "Сейчас",
            "Оригинал",
            "(без текста)",
        ):
            esc = to_ascii(ru)
            for form in (f'"{ru}"', f'"{esc}"'):
                if form in s and f"TelegyouLang.t({form})" not in s:
                    s = s.replace(form, f"TelegyouLang.t({form})")
        eh_path.write_text(to_ascii(s), encoding="ascii")
        print("kgram-fix: EditHistory.previousText added with caching")

# =====================================================================
# 5) MessageObject.java: show before/after text inline for edited messages
# =====================================================================
mo_path = base / "messenger/MessageObject.java"
if mo_path.exists():
    s = mo_path.read_text(encoding="utf-8")
    anchor = "        boolean hasUrls = applyEntities();"
    if "telegyouEditPreview" not in s and s.count(anchor) == 1:
        inject = to_ascii("""        boolean hasUrls = applyEntities();
        // telegyouEditPreview: show before & after text for edited messages (private, group, channel)
        try {
            String telegyouPrev = org.telegram.messenger.EditHistory.previousText(getDialogId(), getId());
            if (telegyouPrev != null && messageOwner != null && !telegyouPrev.equals(messageOwner.message)) {
                String telegyouAfter = messageOwner.message == null ? "" : messageOwner.message;
                String baseText = messageText == null ? "" : messageText.toString();
                int sepIdx = baseText.indexOf('\\u2064');
                android.text.SpannableStringBuilder telegyouSb = sepIdx >= 0
                        ? new android.text.SpannableStringBuilder(messageText.subSequence(0, sepIdx))
                        : new android.text.SpannableStringBuilder(messageText == null ? "" : messageText);
                int pStart = telegyouSb.length();
                String bLbl = org.telegram.messenger.TelegyouLang.t("قبل التعديل: ");
                String aLbl = org.telegram.messenger.TelegyouLang.t("بعد التعديل: ");
                telegyouSb.append('\\u2064').append("\\n\\n")
                        .append(bLbl).append(telegyouPrev)
                        .append("\\n")
                        .append(aLbl).append(telegyouAfter);
                int pEnd = telegyouSb.length();
                telegyouSb.setSpan(new android.text.style.RelativeSizeSpan(0.86f), pStart + 3, pEnd, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                int pColor = org.telegram.ui.ActionBar.Theme.getColor(
                        isOutOwner()
                                ? org.telegram.ui.ActionBar.Theme.key_chat_outTimeText
                                : org.telegram.ui.ActionBar.Theme.key_chat_inTimeText);
                telegyouSb.setSpan(new android.text.style.ForegroundColorSpan(pColor), pStart + 3, pEnd, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                messageText = telegyouSb;
            }
        } catch (Throwable ignoredEditPreview) {}""")
        s = s.replace(anchor, inject, 1)
        mo_path.write_text(s, encoding="utf-8")
        print("kgram-fix: MessageObject inline edit before/after preview added")

# =====================================================================
# 6) index.html: translate hardcoded server count caption to Arabic
# =====================================================================
html_path = Path("TMessagesProj/src/main/assets/telegyou/index.html")
if html_path.exists():
    h = html_path.read_text(encoding="utf-8")
    old_cap = "Количество подключенных пользователей"
    if old_cap in h:
        h = h.replace(old_cap, "عدد المستخدمين المتصلين")
        html_path.write_text(h, encoding="utf-8")
        print("kgram-fix: index.html server count caption localized to Arabic")
PY
