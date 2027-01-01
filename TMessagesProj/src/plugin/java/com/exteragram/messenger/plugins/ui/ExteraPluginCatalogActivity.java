package com.exteragram.messenger.plugins.ui;

import android.os.Bundle;
import android.view.View;

import com.exteragram.messenger.plugins.PluginsConstants;
import com.exteragram.messenger.plugins.PythonPluginsEngine;
import com.exteragram.messenger.preferences.BasePreferencesActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_chatlists;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/** Browses the same default Telegram repositories as the exteraGram catalog. */
public class ExteraPluginCatalogActivity extends BasePreferencesActivity {
    private static final int OPEN_SOURCE = 1;
    private static final int LOAD = 2;
    private static final int FIRST_ROW = 100;
    private static final int PAGE_SIZE = 50;
    private static final int MAX_DOCUMENTS = 2_000;

    private final TLRPC.Chat channel;
    private final ArrayList<TLRPC.Chat> repositories = new ArrayList<>();
    private final ArrayList<TLRPC.Message> documents = new ArrayList<>();
    private final HashSet<Integer> messageIds = new HashSet<>();
    private boolean loading, failed, finished, destroyed;
    private int offset, loadedDocuments;

    public ExteraPluginCatalogActivity(int account) {
        this(account, null);
    }

    private ExteraPluginCatalogActivity(int account, TLRPC.Chat channel) {
        setCurrentAccount(account);
        this.channel = channel;
    }

    @Override
    public boolean onFragmentCreate() {
        if (!super.onFragmentCreate()) return false;
        load();
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        super.onFragmentDestroy();
    }

    @Override
    protected CharSequence getTitle() {
        return channel != null ? channel.title : LocaleController.getString(R.string.ExteraPluginCatalog);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asButton(OPEN_SOURCE, R.drawable.msg_channel, LocaleController.getString(
                channel == null ? R.string.ExteraPluginCatalogFolder : R.string.PluginsOpenChannel)));
        if (channel == null) {
            for (int i = 0; i < repositories.size(); i++) {
                TLRPC.Chat chat = repositories.get(i);
                items.add(UItem.asButton(FIRST_ROW + i, R.drawable.msg_channel, chat.title));
            }
        } else {
            for (int i = 0; i < documents.size(); i++) {
                TLRPC.Document document = MessageObject.getDocument(documents.get(i));
                items.add(UItem.asButton(FIRST_ROW + i, FileLoader.getDocumentFileName(document)));
            }
        }
        if (loading) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.Loading)));
        } else if (failed || !finished) {
            items.add(UItem.asButton(LOAD, LocaleController.getString(failed ? R.string.Retry : R.string.ExteraPluginCatalogMore)));
        } else if (repositories.isEmpty() && documents.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.ExteraPluginCatalogEmpty)));
        } else if (channel != null) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.ExteraPluginCatalogTapFile)));
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        if (item.id == OPEN_SOURCE) {
            if (channel != null) openPost(0);
            else if (getParentActivity() != null) Browser.openUrl(getParentActivity(), PluginsConstants.TRUSTED_PLUGINS_URL);
        } else if (item.id == LOAD) {
            load();
        } else if (item.id >= FIRST_ROW) {
            int index = item.id - FIRST_ROW;
            if (channel == null && index < repositories.size()) {
                presentFragment(new ExteraPluginCatalogActivity(currentAccount, repositories.get(index)));
            } else if (channel != null && index < documents.size()) {
                openPost(documents.get(index).id);
            }
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void openPost(int id) {
        Bundle args = new Bundle();
        args.putLong("chat_id", channel.id);
        if (id > 0) args.putInt("message_id", id);
        if (getMessagesController().checkCanOpenChat(args, this)) {
            ChatActivity chat = new ChatActivity(args);
            chat.setCurrentAccount(currentAccount);
            presentFragment(chat);
        }
    }

    private void update() {
        if (listView != null) listView.adapter.update(true);
    }

    private void load() {
        if (loading || finished || destroyed) return;
        loading = true;
        failed = false;
        update();
        if (channel == null) {
            TL_chatlists.TL_chatlists_checkChatlistInvite req = new TL_chatlists.TL_chatlists_checkChatlistInvite();
            req.slug = PluginsConstants.EXTERA_PLUGIN_FOLDER;
            int requestId = getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) return;
                ArrayList<TLRPC.Peer> peers;
                ArrayList<TLRPC.Chat> chats;
                ArrayList<TLRPC.User> users;
                if (response instanceof TL_chatlists.TL_chatlists_chatlistInvite invite) {
                    peers = invite.peers;
                    chats = invite.chats;
                    users = invite.users;
                } else if (response instanceof TL_chatlists.TL_chatlists_chatlistInviteAlready invite) {
                    peers = new ArrayList<>(invite.already_peers);
                    peers.addAll(invite.missing_peers);
                    chats = invite.chats;
                    users = invite.users;
                } else {
                    loading = false;
                    failed = true;
                    update();
                    return;
                }
                getMessagesController().putChats(chats, false);
                getMessagesController().putUsers(users, false);
                getMessagesStorage().putUsersAndChats(users, chats, true, true);
                HashMap<Long, TLRPC.Chat> byId = new HashMap<>();
                for (TLRPC.Chat chat : chats) byId.put(chat.id, chat);
                HashSet<Long> seen = new HashSet<>();
                for (TLRPC.Peer peer : peers) {
                    TLRPC.Chat chat = byId.get(peer.channel_id);
                    if (chat != null && ChatObject.isChannel(chat) && seen.add(chat.id)) repositories.add(chat);
                }
                loading = false;
                finished = true;
                update();
            }));
            getConnectionsManager().bindRequestToGuid(requestId, classGuid);
        } else {
            TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
            req.peer = MessagesController.getInputPeer(channel);
            req.filter = new TLRPC.TL_inputMessagesFilterDocument();
            req.q = "";
            req.limit = PAGE_SIZE;
            req.offset_id = offset;
            int requestId = getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) return;
                loading = false;
                if (!(response instanceof TLRPC.messages_Messages result)) {
                    failed = true;
                    update();
                    return;
                }
                int nextOffset = offset;
                int before = documents.size();
                for (TLRPC.Message message : result.messages) {
                    if (message.id > 0 && (nextOffset == 0 || message.id < nextOffset)) nextOffset = message.id;
                    TLRPC.Document doc = MessageObject.getDocument(message);
                    if (doc != null && PythonPluginsEngine.isPluginName(FileLoader.getDocumentFileName(doc)) && messageIds.add(message.id)) {
                        documents.add(message);
                    }
                }
                loadedDocuments += result.messages.size();
                finished = result.messages.isEmpty() || nextOffset == offset || loadedDocuments >= MAX_DOCUMENTS;
                offset = nextOffset;
                if (!finished && before == documents.size()) load();
                update();
            }));
            getConnectionsManager().bindRequestToGuid(requestId, classGuid);
        }
    }
}
