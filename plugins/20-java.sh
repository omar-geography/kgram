#!/bin/bash
# Wires exteraGram's PluginsController, PluginsHooks (LSPlant + Chaquopy + ElyxEngine),
# PluginsActivity, and Telegram hook points into kgram.
set -euo pipefail

python3 - <<'PY'
import pathlib, re

M = pathlib.Path("TMessagesProj/src/main/java/org/telegram")

def patch_once(path, marker, old, new, desc, count=1):
    p = pathlib.Path(path)
    s = p.read_text(encoding="utf-8")
    if marker in s:
        print(f"plugins-java: {desc} (already present)")
        return
    if s.count(old) != count:
        raise RuntimeError(f"plugins-java: anchor for {desc} in {path} matched {s.count(old)} times (expected {count})")
    s = s.replace(old, new, count)
    p.write_text(s, encoding="utf-8")
    print(f"plugins-java: {desc}")

# 1) NotificationCenter events required by exteraGram plugins runtime
patch_once(
    M / "messenger/NotificationCenter.java",
    "pluginsUpdated =",
    "    private static int totalEvents = 1;",
    """    private static int totalEvents = 1;
    public static final int pluginsUpdated = totalEvents++;
    public static final int pluginIsNotResponding = totalEvents++;
    public static final int pluginMenuItemsUpdated = totalEvents++;
    public static final int pluginSettingsRegistered = totalEvents++;
    public static final int pluginSettingsUnregistered = totalEvents++;
    public static final int pluginsPySdkInfoChanged = totalEvents++;
    public static final int pluginAnalyzerUpdateChanged = totalEvents++;""",
    "NotificationCenter plugin events"
)

# 2) ApplicationLoader: applyArtOpts + start plugin engine safely
patch_once(
    M / "messenger/ApplicationLoader.java",
    "PluginsController.applyArtOpts()",
    "        super.onCreate();",
    """        super.onCreate();
        try { com.exteragram.messenger.plugins.PluginsController.applyArtOpts(); } catch (Throwable ignore) {}""",
    "ApplicationLoader.applyArtOpts"
)

# 3) LaunchActivity: loadPluginSettings + APP_PAUSE / APP_STOP / APP_RESUME
patch_once(
    M / "ui/LaunchActivity.java",
    "PluginsController.getInstance().loadPluginSettings()",
    "        super.onCreate(savedInstanceState);",
    """        super.onCreate(savedInstanceState);
        try { com.exteragram.messenger.plugins.PluginsController.getInstance().loadPluginSettings(); } catch (Throwable ignore) {}""",
    "LaunchActivity.loadPluginSettings"
)

for ev, const in [("Pause", "APP_PAUSE"), ("Resume", "APP_RESUME")]:
    patch_once(
        M / "ui/LaunchActivity.java",
        f"PluginsConstants.{const}",
        f"    protected void on{ev}() {{",
        f"    protected void on{ev}() {{\n        try {{ com.exteragram.messenger.plugins.PluginsController.getInstance().executeOnAppEvent(com.exteragram.messenger.plugins.PluginsConstants.{const}); }} catch (Throwable ignore) {{}}",
        f"LaunchActivity.on{ev}"
    )

patch_once(
    M / "ui/LaunchActivity.java",
    "PluginsConstants.APP_STOP",
    "        GramWalletStorageAuth.onActivityStopped(this);",
    "        GramWalletStorageAuth.onActivityStopped(this);\n        try { com.exteragram.messenger.plugins.PluginsController.getInstance().executeOnAppEvent(com.exteragram.messenger.plugins.PluginsConstants.APP_STOP); } catch (Throwable ignore) {}",
    "LaunchActivity.onStop"
)

# 4) MessagesController: executeUpdatesHook & executeUpdateHook
patch_once(
    M / "messenger/MessagesController.java",
    "executeUpdatesHook(",
    "    public void processUpdates(final TLRPC.Updates updates, boolean fromQueue) {",
    """    public void processUpdates(TLRPC.Updates updates, boolean fromQueue) {
        try {
            com.exteragram.messenger.plugins.hooks.PluginsHooks hooks = com.exteragram.messenger.plugins.PluginsController.getInstance();
            if (hooks.hasEventHooks() && updates != null) {
                updates = hooks.executeUpdatesHook(updates.getClass().getSimpleName(), currentAccount, updates);
                if (updates == null) return;
            }
        } catch (Throwable ignore) {}""",
    "MessagesController.processUpdates hook"
)

patch_once(
    M / "messenger/MessagesController.java",
    "executeUpdateHook(",
    "            TLRPC.Update baseUpdate = updates.get(c);",
    """            TLRPC.Update baseUpdate = updates.get(c);
            try {
                com.exteragram.messenger.plugins.hooks.PluginsHooks hooks = com.exteragram.messenger.plugins.PluginsController.getInstance();
                if (hooks.hasEventHooks() && baseUpdate != null) {
                    baseUpdate = hooks.executeUpdateHook(baseUpdate.getClass().getSimpleName(), currentAccount, baseUpdate);
                    if (baseUpdate == null) continue;
                }
            } catch (Throwable ignore) {}""",
    "MessagesController.processUpdateArray hook"
)

# 5) SendMessagesHelper: executeSendMessageHook
patch_once(
    M / "messenger/SendMessagesHelper.java",
    "executeSendMessageHook(",
    "    public void sendMessage(SendMessageParams sendMessageParams) {",
    """    public void sendMessage(SendMessageParams sendMessageParams) {
        try {
            com.exteragram.messenger.plugins.hooks.PluginsHooks hooks = com.exteragram.messenger.plugins.PluginsController.getInstance();
            if (hooks.hasEventHooks()) {
                SendMessageParams modified = hooks.executeSendMessageHook(currentAccount, sendMessageParams);
                if (modified == null) return;
                sendMessageParams = modified;
            }
        } catch (Throwable ignore) {}""",
    "SendMessagesHelper.sendMessage hook"
)

# 6) ConnectionsManager: executePreRequestHook & executePostRequestHook
patch_once(
    M / "tgnet/ConnectionsManager.java",
    "executePreRequestHook(",
    "        try {\n            NativeByteBuffer buffer = new NativeByteBuffer(object.getObjectSize());",
    """        try {
            final com.exteragram.messenger.plugins.hooks.PluginsHooks hooks = com.exteragram.messenger.plugins.PluginsController.getInstance();
            final boolean runHooks = hooks.hasEventHooks();
            final String requestName = runHooks && object != null ? object.getClass().getSimpleName() : null;
            if (runHooks && object != null) {
                TLObject modifiedReq = hooks.executePreRequestHook(requestName, currentAccount, object);
                if (modifiedReq == null) {
                    if (onComplete != null) onComplete.run(null, null);
                    return;
                }
                object = modifiedReq;
            }
            final TLObject finalObject = object;
            NativeByteBuffer buffer = new NativeByteBuffer(object.getObjectSize());""",
    "ConnectionsManager pre-request hook"
)

patch_once(
    M / "tgnet/ConnectionsManager.java",
    "executePostRequestHook(",
    "                    final TLObject finalResponse = resp;\n                    final TLRPC.TL_error finalError = error;",
    """                    TLObject postResp = resp;
                    TLRPC.TL_error postErr = error;
                    if (hooks.hasEventHooks()) {
                        try {
                            String postName = requestName != null ? requestName : (finalObject != null ? finalObject.getClass().getSimpleName() : "");
                            com.exteragram.messenger.plugins.hooks.PluginsHooks.PostRequestResult postResult = hooks.executePostRequestHook(postName, currentAccount, resp, error);
                            postResp = postResult.getResponse();
                            postErr = postResult.getError();
                        } catch (Throwable ignore) {}
                    }
                    final TLObject finalResponse = postResp;
                    final TLRPC.TL_error finalError = postErr;""",
    "ConnectionsManager post-request hook"
)

# 7) ChatActivity: MESSAGE_CONTEXT_MENU items via exteraGram PluginsMenuWrapper
patch_once(
    M / "ui/ChatActivity.java",
    "PluginsMenuWrapper",
    "            ReactionsContainerLayout finalReactionsLayout1 = reactionsLayout;",
    """            try {
                com.exteragram.messenger.plugins.utils.MenuContextBuilder ctxData = com.exteragram.messenger.plugins.utils.MenuContextBuilder.from(ChatActivity.this)
                        .account(currentAccount)
                        .message(selectedObject)
                        .chat(currentChat)
                        .user(currentUser);
                java.util.List<com.exteragram.messenger.plugins.hooks.MenuItemRecord> pluginMenuItems = com.exteragram.messenger.plugins.PluginsController.getInstance().getMenuItemsForLocation(com.exteragram.messenger.plugins.PluginsConstants.MenuItemTypes.MESSAGE_CONTEXT_MENU, ctxData);
                if (pluginMenuItems != null && !pluginMenuItems.isEmpty()) {
                    com.exteragram.messenger.plugins.ui.components.PluginsMenuWrapper pluginsPopup = new com.exteragram.messenger.plugins.ui.components.PluginsMenuWrapper(popupLayout.getSwipeBack(), pluginMenuItems, com.exteragram.messenger.plugins.PluginsConstants.MenuItemTypes.MESSAGE_CONTEXT_MENU, ctxData.build(), getResourceProvider()) {
                        @Override
                        protected void closeMenu() {
                            ChatActivity.this.closeMenu(false);
                        }
                    };
                    final int swipeIndex = popupLayout.getSwipeBack().addViewToSwipeBack(pluginsPopup.getSwipeBack());
                    org.telegram.ui.ActionBar.ActionBarMenuSubItem pluginsItem = new org.telegram.ui.ActionBar.ActionBarMenuSubItem(getParentActivity(), true, true, getResourceProvider());
                    pluginsItem.setTextAndIcon(org.telegram.messenger.LocaleController.getString(org.telegram.messenger.R.string.Plugins), org.telegram.messenger.R.drawable.msg_plugins);
                    pluginsItem.setSubtext(pluginMenuItems.size() + " items");
                    pluginsItem.setOnClickListener(v -> popupLayout.getSwipeBack().openForeground(swipeIndex));
                    popupLayout.addView(pluginsItem);
                }
            } catch (Throwable ignore) {}
            ReactionsContainerLayout finalReactionsLayout1 = reactionsLayout;""",
    "ChatActivity message context menu"
)

# 8) SettingsActivity: add Plugins entry opening exteraGram's real PluginsActivity
settings_p = M / "ui/SettingsActivity.java"
s = settings_p.read_text(encoding="utf-8")
if "com.exteragram.messenger.plugins.ui.PluginsActivity" not in s:
    row = '        items.add(SettingCell.Factory.of(7778, IconBackgroundColors.ORANGE_DEEP.top, IconBackgroundColors.ORANGE_DEEP.bottom, R.drawable.msg_plugins, LocaleController.getString(R.string.Plugins), "kgram + exteraGram"));'
    s, rows = re.subn(r'(?m)^([ \t]*items\.add\(SettingCell\.Factory\.of\(1,.*\);\s*)$', lambda m: row + "\n" + m.group(1), s, count=1)
    s, clicks = re.subn(r'(?m)(^[ \t]*case 10:\s*\n[ \t]*presentSettingFragment\(new LanguageSelectActivity\(\)\);\s*\n[ \t]*break;)',
                       lambda m: m.group(1) + "\n            case 7778:\n                presentSettingFragment(new com.exteragram.messenger.plugins.ui.PluginsActivity());\n                break;", s, count=1)
    if rows != 1 or clicks != 1:
        raise RuntimeError(f"plugins-java: SettingsActivity anchor failed (rows={rows}, clicks={clicks})")
    settings_p.write_text(s, encoding="utf-8")
    print("plugins-java: SettingsActivity entry added")

# 9) Route TelegyouPluginsFragment & TelegyouPluginOpen to exteraGram PluginsActivity & InstallPluginBottomSheet
frag_p = M / "ui/TelegyouPluginsFragment.java"
if frag_p.exists():
    frag_p.write_text("""package org.telegram.ui;

import com.exteragram.messenger.plugins.ui.PluginsActivity;

public class TelegyouPluginsFragment extends PluginsActivity {
}
""", encoding="utf-8")
    print("plugins-java: TelegyouPluginsFragment now extends exteraGram PluginsActivity")

open_p = M / "ui/TelegyouPluginOpen.java"
if open_p.exists():
    open_p.write_text("""package org.telegram.ui;

import com.exteragram.messenger.plugins.PluginsController;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.BaseFragment;
import java.io.File;

public class TelegyouPluginOpen {
    public static boolean isPlugin(MessageObject msg) {
        if (msg == null) return false;
        String name = msg.getDocumentName();
        return name != null && (name.endsWith(".plugin") || name.endsWith(".py"));
    }

    public static void open(BaseFragment fragment, MessageObject msg, File file) {
        if (fragment == null || file == null || !file.exists()) return;
        PluginsController.getInstance().showInstallDialog(fragment, msg, file.getAbsolutePath());
    }
}
""", encoding="utf-8")
    print("plugins-java: TelegyouPluginOpen routed to PluginsController.showInstallDialog")
PY
