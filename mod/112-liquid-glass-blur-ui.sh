#!/bin/bash
# kgram Liquid Glass UI & Message Focus Blur (matching reference screenshots 1, 2, 3):
# 1) Enable real-time frosted blur behind focused messages on long-press (ChatActivity + ScrimOptions).
# 2) Frosted translucent glass surfaces + crisp rim strokes on context menu, reaction pill,
#    top search/tab pills, bottom tab capsule, chat header, and bottom input bar.
# 3) Deep dark surface + vivid vertical purple-to-blue outgoing bubble gradient in dark mode.
set -e
python3 - <<'PY'
from pathlib import Path
import sys

sys.path.insert(0, "mod")
from _ascii import to_ascii

base = Path("TMessagesProj/src/main/java/org/telegram")

# =====================================================================
# 1) ChatActivity.java: always blur chat background behind focused message on long-press
# =====================================================================
ca_path = base / "ui/ChatActivity.java"
if ca_path.exists():
    s = ca_path.read_text(encoding="utf-8")
    old1 = """    private void dimBehindView(View view, boolean enable) {
        dimBehindView(view, false, enable);
    }"""
    new1 = """    private void dimBehindView(View view, boolean enable) {
        boolean kgramBlur = enable && (view instanceof org.telegram.ui.Cells.ChatMessageCell || view instanceof org.telegram.ui.Cells.ChatActionCell);
        dimBehindView(view, kgramBlur, enable);
    }"""
    if old1 in s:
        s = s.replace(old1, new1, 1)
        print("kgram-glass: ChatActivity.dimBehindView(View, boolean) blur enabled")

    old2 = """    private void dimBehindView(View view, float value) {
        setScrimView(view);
        dimBehindView(value, false, view != sideControlsButtonsLayout);
    }"""
    new2 = """    private void dimBehindView(View view, float value) {
        setScrimView(view);
        boolean kgramBlur = value > 0f && (view instanceof org.telegram.ui.Cells.ChatMessageCell || view instanceof org.telegram.ui.Cells.ChatActionCell);
        dimBehindView(value, kgramBlur, view != sideControlsButtonsLayout);
    }"""
    if old2 in s:
        s = s.replace(old2, new2, 1)
        print("kgram-glass: ChatActivity.dimBehindView(View, float) blur enabled")

    ca_path.write_text(s, encoding="utf-8")

# =====================================================================
# 2) ScrimOptions.java: richer dreamy dark blur with subtle color glow (Image 1)
# =====================================================================
so_path = base / "ui/Components/ScrimOptions.java"
if so_path.exists():
    s = so_path.read_text(encoding="utf-8")
    s = s.replace(
        "AndroidUtilities.adjustSaturationColorMatrix(colorMatrixBg, Theme.isCurrentThemeDark() ? .04f : +.25f);",
        "AndroidUtilities.adjustSaturationColorMatrix(colorMatrixBg, Theme.isCurrentThemeDark() ? +.30f : +.25f);",
    )
    s = s.replace(
        "AndroidUtilities.adjustBrightnessColorMatrix(colorMatrixBg, Theme.isCurrentThemeDark() ? -.04f : -.07f);",
        "AndroidUtilities.adjustBrightnessColorMatrix(colorMatrixBg, Theme.isCurrentThemeDark() ? -.09f : -.07f);",
    )
    s = s.replace("        }, 15);", "        }, 18);")
    so_path.write_text(s, encoding="utf-8")
    print("kgram-glass: ScrimOptions blur glow tuned")

# =====================================================================
# 3) BlurredBackgroundProviderImpl.java: Liquid Glass translucent frosted surfaces + crisp rim
# =====================================================================
bp_path = base / "ui/Components/blur3/drawable/color/impl/BlurredBackgroundProviderImpl.java"
if bp_path.exists():
    s = bp_path.read_text(encoding="utf-8")

    # 3a) Message context menu & reaction pill (Image 1)
    old_menu = """    public static BlurredBackgroundProvider messageMenuBackground(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
                .setBackgroundColor((r, isDark) -> {
                    if (!LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR)) {
                        return Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground);
                    }
                    return Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground), isDark ? 0.85f : 0.825f);
                })
                .setStrokeColorTop(0x44FFFFFF, 0)
                .setStrokeColorBottom(0x22FFFFFF, 0)
                .setShadowColor(0x38000000, 0)
                .setShadowLayer(dpf2(3.5f), 0, 0)
                .setStrokeWidth(dpf2(2 / 3f), dpf2(2 / 3f))
                .build();
    }"""
    new_menu = """    public static BlurredBackgroundProvider messageMenuBackground(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
                .setBackgroundColor((r, isDark) -> {
                    if (!LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR)) {
                        return isDark ? 0xCC161422 : Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground);
                    }
                    return isDark ? 0x8F181526 : Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground), 0.80f);
                })
                .setStrokeColorTop(0x44FFFFFF, 0x3DFFFFFF)
                .setStrokeColorBottom(0x22FFFFFF, 0x1DFFFFFF)
                .setShadowColor(0x38000000, 0x40000000)
                .setShadowLayer(dpf2(4f), 0, dpf2(1f))
                .setStrokeWidth(dpf2(0.8f), dpf2(0.8f))
                .build();
    }"""
    if old_menu in s:
        s = s.replace(old_menu, new_menu, 1)
        print("kgram-glass: messageMenuBackground updated")

    old_scrim_menu = """    public static BlurredBackgroundProvider scrimMenuBackground(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
            .setBackgroundColor((r, isDark) ->
                Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground, r), isDark ? 0.85f : 0.825f))
            .setStrokeColorTop(0x44FFFFFF, 0)
            .setStrokeColorBottom(0x22FFFFFF, 0)
            .setShadowColor(0x26000000, 0)
            .setShadowLayer(dpf2(4f), 0, 0)
            .setStrokeWidth(dpf2(2 / 3f), dpf2(2 / 3f))
            .build();
    }"""
    new_scrim_menu = """    public static BlurredBackgroundProvider scrimMenuBackground(Theme.ResourcesProvider resourcesProvider) {
        return new BlurredBackgroundProviderBuilder(resourcesProvider)
            .setBackgroundColor((r, isDark) ->
                isDark ? 0x8F181526 : Theme.multAlpha(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground, r), 0.80f))
            .setStrokeColorTop(0x44FFFFFF, 0x3DFFFFFF)
            .setStrokeColorBottom(0x22FFFFFF, 0x1DFFFFFF)
            .setShadowColor(0x26000000, 0x40000000)
            .setShadowLayer(dpf2(4f), 0, dpf2(1f))
            .setStrokeWidth(dpf2(0.8f), dpf2(0.8f))
            .build();
    }"""
    if old_scrim_menu in s:
        s = s.replace(old_scrim_menu, new_scrim_menu, 1)
        print("kgram-glass: scrimMenuBackground updated")

    # 3b) Bottom main tab capsule (Image 2)
    s = s.replace(
        ".setBackgroundColor((r, isDark) -> isDark ? 0xB3000000 : 0xD9E4E6EA)",
        ".setBackgroundColor((r, isDark) -> isDark ? 0xAD0D0D14 : 0xD9E4E6EA)",
    )
    s = s.replace(
        ".setStrokeColorTop(0x80FFFFFF, 0x66FFFFFF)",
        ".setStrokeColorTop(0x80FFFFFF, 0x4DFFFFFF)",
    )
    s = s.replace(
        ".setStrokeColorBottom(0x40FFFFFF, 0x2EFFFFFF)",
        ".setStrokeColorBottom(0x40FFFFFF, 0x24FFFFFF)",
    )

    # 3c) Top panel / search bar / folder pill tabs (Image 2)
    old_top = """            .setStrokeColorTop(0x11000000, 0x06FFFFFF)
            .setStrokeColorBottom(0x20000000, 0x11FFFFFF)"""
    new_top = """            .setStrokeColorTop(0x11000000, 0x38FFFFFF)
            .setStrokeColorBottom(0x20000000, 0x1BFFFFFF)"""
    if old_top in s:
        s = s.replace(old_top, new_top)
        print("kgram-glass: topPanel/topPanelTabs dark glass rim enhanced")

    # 3d) Chat top/bottom floating glass pills (Image 3)
    s = s.replace(
        "final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;\n                    final int colorBg = Theme.getColor(Theme.key_chat_messagePanelBackground, r);\n                    return Theme.multAlpha(colorBg, alpha);",
        "final float alpha = isDark ? 0.68f : (LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f);\n                    final int colorBg = isDark ? 0xFF101018 : Theme.getColor(Theme.key_chat_messagePanelBackground, r);\n                    return Theme.multAlpha(colorBg, alpha);",
    )
    s = s.replace(
        "final float alpha = LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f;\n                    final int colorBg = Theme.getColor(Theme.key_chat_topPanelBackground, r);\n                    return Theme.multAlpha(colorBg, alpha);",
        "final float alpha = isDark ? 0.68f : (LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS) ? 0.85f : 0.76f);\n                    final int colorBg = isDark ? 0xFF101018 : Theme.getColor(Theme.key_chat_topPanelBackground, r);\n                    return Theme.multAlpha(colorBg, alpha);",
    )
    s = s.replace(
        ".setStrokeColorTop(0xFFFFFFFF, 0x28FFFFFF)\n                .setStrokeColorBottom(0xFFFFFFFF, 0x14FFFFFF)",
        ".setStrokeColorTop(0xFFFFFFFF, 0x3DFFFFFF)\n                .setStrokeColorBottom(0xFFFFFFFF, 0x1DFFFFFF)",
    )
    s = s.replace(
        ".setStrokeColorTop(0xFFFFFFFF, 0x20FFFFFF)\n                .setStrokeColorBottom(0xFFFFFFFF, 0x14FFFFFF)",
        ".setStrokeColorTop(0xFFFFFFFF, 0x38FFFFFF)\n                .setStrokeColorBottom(0xFFFFFFFF, 0x1BFFFFFF)",
    )

    bp_path.write_text(s, encoding="utf-8")

# =====================================================================
# 4) TelegyouExpressive.java: vivid purple->blue outgoing gradient & deep black dark surface (Images 2 & 3)
# =====================================================================
te_path = base / "messenger/TelegyouExpressive.java"
if te_path.exists():
    s = te_path.read_text(encoding="utf-8")
    old_grad = "if (key == Theme.key_chat_outBubbleGradient1 || key == Theme.key_chat_outBubbleGradient2 || key == Theme.key_chat_outBubbleGradient3) return 0;"
    new_grad = """if (key == Theme.key_chat_outBubbleGradient1) return isDark ? 0xFF8B4CFF : 0;
        if (key == Theme.key_chat_outBubbleGradient2) return isDark ? 0xFF5E60FF : 0;
        if (key == Theme.key_chat_outBubbleGradient3) return isDark ? 0xFF3B82F6 : 0;"""
    if old_grad in s:
        s = s.replace(old_grad, new_grad, 1)
        print("kgram-glass: TelegyouExpressive purple-to-blue outgoing bubble gradient enabled")

    old_out_txt = "if (key == Theme.key_chat_messageTextOut) return onOut;"
    new_out_txt = "if (key == Theme.key_chat_messageTextOut) return isDark ? 0xFFFFFFFF : onOut;"
    if old_out_txt in s:
        s = s.replace(old_out_txt, new_out_txt, 1)

    old_out_time = """if (key == Theme.key_chat_outTimeText || key == Theme.key_chat_outSentCheck || key == Theme.key_chat_outSentCheckRead) {
            return ColorUtils.setAlphaComponent(onOut, 200);
        }"""
    new_out_time = """if (key == Theme.key_chat_outTimeText || key == Theme.key_chat_outSentCheck || key == Theme.key_chat_outSentCheckRead) {
            return isDark ? 0xD9FFFFFF : ColorUtils.setAlphaComponent(onOut, 200);
        }"""
    if old_out_time in s:
        s = s.replace(old_out_time, new_out_time, 1)

    old_wp = "if (key == Theme.key_chat_wallpaper || key == Theme.key_chat_wallpaper_gradient_to1) return chatSurface(isDark);"
    new_wp = "if (key == Theme.key_chat_wallpaper || key == Theme.key_chat_wallpaper_gradient_to1) return isDark ? 0xFF07070C : chatSurface(isDark);"
    if old_wp in s:
        s = s.replace(old_wp, new_wp, 1)

    te_path.write_text(to_ascii(s), encoding="ascii")
PY
