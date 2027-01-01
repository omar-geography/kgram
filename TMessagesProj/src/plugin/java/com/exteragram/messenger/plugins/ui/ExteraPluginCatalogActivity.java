package com.exteragram.messenger.plugins.ui;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;

import com.exteragram.messenger.plugins.PluginsConstants;
import com.exteragram.messenger.plugins.PluginsController;
import com.exteragram.messenger.plugins.PythonPluginsEngine;
import com.exteragram.messenger.preferences.BasePreferencesActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_chatlists;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** Browses the same default Telegram repositories as the exteraGram catalog. */
public class ExteraPluginCatalogActivity extends BasePreferencesActivity implements NotificationCenter.NotificationCenterDelegate {
    private static final int OPEN_SOURCE = 1;
    private static final int LOAD = 2;
    private static final int SORT = 3;
    private static final int CATEGORY = 4;
    private static final int FIRST_ROW = 100;
    private static final long MAX_METADATA_FILE = 10L * 1024 * 1024;
    private static final long MAX_INSTALL_FILE = 128L * 1024 * 1024;
    private static final int PAGE_SIZE = 50;
    private static final int MAX_DOCUMENTS = 2_000;

    private final TLRPC.Chat channel;
    private final ArrayList<TLRPC.Chat> repositories = new ArrayList<>();
    private final ArrayList<Entry> documents = new ArrayList<>();
    private final ArrayDeque<Entry> metadataQueue = new ArrayDeque<>();
    private final HashMap<String, ArrayList<Entry>> pendingFiles = new HashMap<>();
    private int metadataJobs;
    private Entry requestedInstall;
    private String query = "", category = "";
    private boolean popular, readingHistory;

    private static class Entry {
        final TLRPC.Message message;
        final TLRPC.Document document;
        final String filename;
        Map<String, String> metadata = Collections.emptyMap();

        Entry(TLRPC.Message message, TLRPC.Document document) {
            this.message = message;
            this.document = document;
            filename = FileLoader.getDocumentFileName(document);
        }

        String value(String key) {
            return metadata.getOrDefault(key, "");
        }

        String name() {
            String title = value("name");
            return title.isEmpty() ? filename : title;
        }
    }
    private final HashSet<Long> documentIds = new HashSet<>();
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
        if (channel != null) {
            getNotificationCenter().addObserver(this, NotificationCenter.fileLoaded);
            getNotificationCenter().addObserver(this, NotificationCenter.fileLoadFailed);
        }
        load();
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        destroyed = true;
        if (channel != null) {
            getNotificationCenter().removeObserver(this, NotificationCenter.fileLoaded);
            getNotificationCenter().removeObserver(this, NotificationCenter.fileLoadFailed);
        }
        pendingFiles.clear();
        metadataQueue.clear();
        metadataPending.clear();
        requestedInstall = null;
        AndroidUtilities.cancelRunOnUIThread(redraw);
        super.onFragmentDestroy();
    }

    @Override
    protected CharSequence getTitle() {
        return channel != null ? channel.title : LocaleController.getString(R.string.ExteraPluginCatalog);
    }

    @Override
    public View createView(Context context) {
        View view = super.createView(context);
        actionBar.createMenu().addItem(1, R.drawable.ic_ab_search)
                .setIsSearchField(true)
                .setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                    @Override
                    public void onSearchCollapse() {
                        filter("");
                    }

                    @Override
                    public void onTextChanged(EditText editText) {
                        filter(editText.getText().toString());
                    }
                }).setSearchFieldHint(LocaleController.getString(R.string.Search));
        return view;
    }

    private void filter(String text) {
        query = text.trim().toLowerCase(Locale.ROOT);
        update();
        if (listView != null) listView.scrollToPosition(0);
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        int visible = 0;
        if (channel == null) {
            for (int i = 0; i < repositories.size(); i++) {
                TLRPC.Chat chat = repositories.get(i);
                if (!chat.title.toLowerCase(Locale.ROOT).contains(query)) continue;
                UItem row = UItem.asButton(FIRST_ROW + i, R.drawable.msg_channel, chat.title);
                row.object2 = chat;
                items.add(row);
                visible++;
            }
        } else {
            items.add(UItem.asButton(SORT, LocaleController.getString(R.string.SortBy),
                    LocaleController.getString(popular ? R.string.ExteraPluginCatalogPopular : R.string.SortByTime)));
            if (!categories().isEmpty()) {
                items.add(UItem.asButton(CATEGORY, LocaleController.getString(R.string.ExteraPluginCatalogCategories), categoryTitle(category)));
            }
            ArrayList<Entry> newest = new ArrayList<>(documents);
            newest.sort(Comparator.comparingInt((Entry e) -> Math.max(e.message.date, e.message.edit_date))
                    .thenComparingInt(e -> e.message.id).reversed());
            HashSet<String> seenIds = new HashSet<>(), readyFilenames = new HashSet<>();
            for (Entry entry : newest) if (!entry.value("id").isEmpty()) readyFilenames.add(entry.filename.toLowerCase(Locale.ROOT));
            ArrayList<Entry> rows = new ArrayList<>();
            for (Entry entry : newest) {
                String id = entry.value("id");
                String filename = entry.filename.toLowerCase(Locale.ROOT);
                if (id.isEmpty() && readyFilenames.contains(filename)) continue;
                if (!seenIds.add(id.isEmpty() ? "file:" + filename : "id:" + id)) continue;
                if (!category.isEmpty() && !hasCategory(entry, category)) continue;
                if (!(entry.name() + " " + entry.value("author") + " " + entry.filename + " " + entry.value("description"))
                        .toLowerCase(Locale.ROOT).contains(query)) continue;
                rows.add(entry);
            }
            if (popular) rows.sort(Comparator.comparingInt((Entry e) -> e.message.views).reversed());
            for (Entry entry : rows) {
                String version = entry.value("version"), author = entry.value("author");
                String details = version.isEmpty() ? author : author.isEmpty() ? version : version + " · " + author;
                UItem row = UItem.asButton(FIRST_ROW + visible, entry.name(), details);
                row.object2 = entry;
                items.add(row);
                visible++;
            }
        }
        if (loading) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.Loading)));
        } else if (failed || !finished) {
            items.add(UItem.asButton(LOAD, LocaleController.getString(failed ? R.string.Retry : R.string.ExteraPluginCatalogMore)));
        }
        if (visible == 0 && !loading && !failed) {
            items.add(UItem.asShadow(LocaleController.getString(query.isEmpty() && category.isEmpty()
                    ? R.string.ExteraPluginCatalogEmpty : R.string.NoResult)));
        }
        items.add(UItem.asButton(OPEN_SOURCE, R.drawable.msg_channel, LocaleController.getString(
                channel == null ? R.string.ExteraPluginCatalogFolder : R.string.PluginsOpenChannel)));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item == null) return;
        if (item.id == OPEN_SOURCE) {
            if (channel != null) openPost(0);
            else if (getParentActivity() != null) Browser.openUrl(getParentActivity(), PluginsConstants.TRUSTED_PLUGINS_URL);
        } else if (item.id == LOAD) {
            load();
        } else if (item.id == SORT) {
            popular = !popular;
            update();
        } else if (item.id == CATEGORY) {
            chooseCategory();
        } else if (item.object2 instanceof TLRPC.Chat chat) {
            presentFragment(new ExteraPluginCatalogActivity(currentAccount, chat));
        } else if (item.object2 instanceof Entry entry) {
            showDetails(entry);
        }
    }

    private TreeSet<String> categories() {
        TreeSet<String> values = new TreeSet<>();
        for (Entry entry : documents) {
            for (String token : entry.value("category").toLowerCase(Locale.ROOT).split(",")) {
                String value = token.trim();
                if (value.matches("[a-z][a-z_-]{0,30}")) values.add(value);
            }
        }
        return values;
    }

    private boolean hasCategory(Entry entry, String value) {
        for (String token : entry.value("category").split(",")) {
            if (value.equalsIgnoreCase(token.trim())) return true;
        }
        return false;
    }

    private String categoryTitle(String value) {
        int res = switch (value) {
            case "" -> R.string.ExteraPluginCatalogAll;
            case "appearance" -> R.string.ExteraPluginCatalogAppearance;
            case "chats" -> R.string.ExteraPluginCatalogChats;
            case "media" -> R.string.ExteraPluginCatalogMedia;
            case "privacy" -> R.string.ExteraPluginCatalogPrivacy;
            case "tools" -> R.string.ExteraPluginCatalogTools;
            case "integrations" -> R.string.ExteraPluginCatalogIntegrations;
            case "fun" -> R.string.ExteraPluginCatalogFun;
            case "libraries" -> R.string.ExteraPluginCatalogLibraries;
            default -> 0;
        };
        return res == 0 ? value : LocaleController.getString(res);
    }

    private void chooseCategory() {
        if (getParentActivity() == null) return;
        ArrayList<String> values = new ArrayList<>();
        values.add("");
        values.addAll(categories());
        CharSequence[] labels = new CharSequence[values.size()];
        for (int i = 0; i < values.size(); i++) labels[i] = categoryTitle(values.get(i));
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(LocaleController.getString(R.string.ExteraPluginCatalogCategories))
                .setItems(labels, (dialog, index) -> { category = values.get(index); update(); })
                .create());
    }

    private void showDetails(Entry entry) {
        if (getParentActivity() == null) return;
        String description = entry.value("description");
        if (TextUtils.isEmpty(description)) description = entry.message.message;
        if (TextUtils.isEmpty(description)) description = LocaleController.getString(R.string.PluginNoDescription);
        if (description.length() > 2000) description = description.substring(0, 2000) + "…";
        showDialog(new AlertDialog.Builder(getParentActivity(), getResourceProvider())
                .setTitle(entry.name()).setMessage(description)
                .setPositiveButton(LocaleController.getString(R.string.InstallPlugin), (d, w) -> install(entry))
                .setNeutralButton(LocaleController.getString(R.string.ExteraPluginCatalogPost), (d, w) -> openPost(entry.message.id))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null).create());
    }

    private File cachedFile(Entry entry) {
        File cache = getFileLoader().getPathToAttach(entry.document, true);
        if (cache.isFile() && cache.length() == entry.document.size) return cache;
        File regular = getFileLoader().getPathToAttach(entry.document, false);
        return regular.isFile() && regular.length() == entry.document.size ? regular : null;
    }

    private void install(Entry entry) {
        if (entry.document.size <= 0 || entry.document.size > MAX_INSTALL_FILE) {
            showError();
            return;
        }
        File file = cachedFile(entry);
        if (file != null) {
            openInstallPreview(entry, file);
            return;
        }
        requestedInstall = entry;
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, LocaleController.getString(R.string.Downloading)).show();
        download(entry, FileLoader.PRIORITY_NORMAL);
    }

    private void openInstallPreview(Entry entry, File file) {
        if (destroyed || !isLastFragment() || getParentActivity() == null) return;
        MessageObject message = new MessageObject(currentAccount, entry.message, false, false);
        PluginsController.getInstance().showInstallDialog(this, message, file);
    }

    private void showError() {
        if (!destroyed && isLastFragment() && getParentActivity() != null) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.error, LocaleController.getString(R.string.ErrorOccurred)).show();
        }
    }

    private void download(Entry entry, int priority) {
        String name = FileLoader.getAttachFileName(entry.document);
        ArrayList<Entry> entries = pendingFiles.computeIfAbsent(name, ignored -> new ArrayList<>());
        boolean start = entries.isEmpty();
        if (!entries.contains(entry)) entries.add(entry);
        if (start || priority == FileLoader.PRIORITY_NORMAL) {
            getFileLoader().loadFile(entry.document, new MessageObject(currentAccount, entry.message, false, false), priority, 1);
        }
    }

    private void pumpMetadata() {
        while (!destroyed && metadataJobs < 3 && !metadataQueue.isEmpty()) {
            Entry entry = metadataQueue.removeFirst();
            metadataJobs++;
            File file = cachedFile(entry);
            if (file == null) {
                metadataPending.add(entry);
                download(entry, FileLoader.PRIORITY_LOW);
            } else readMetadata(entry, file);
        }
    }

    private void readMetadata(Entry entry, File file) {
        PluginsController.runOnPluginsQueue(() -> {
            Map<String, String> data = Collections.emptyMap();
            try {
                data = PythonPluginsEngine.INSTANCE.parsePluginMetadata(file.getAbsolutePath());
            } catch (Exception error) {
                FileLog.w("Failed to read catalog metadata for " + entry.filename + ": " + error.getMessage());
            }
            final Map<String, String> result = data;
            AndroidUtilities.runOnUIThread(() -> {
                if (destroyed) return;
                entry.metadata = result;
                completeMetadata();
            });
        });
    }

    private final Runnable redraw = this::update;
    private final HashSet<Entry> metadataPending = new HashSet<>();

    private void completeMetadata() {
        metadataJobs--;
        AndroidUtilities.cancelRunOnUIThread(redraw);
        AndroidUtilities.runOnUIThread(redraw, 90);
        pumpMetadata();
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (destroyed || account != currentAccount || args.length == 0 || !(args[0] instanceof String name)) return;
        ArrayList<Entry> entries = pendingFiles.remove(name);
        if (entries == null) return;
        for (Entry entry : entries) {
            File file = null;
            if (id == NotificationCenter.fileLoaded) {
                file = args.length > 1 && args[1] instanceof File downloaded && downloaded.isFile()
                        && downloaded.length() == entry.document.size ? downloaded : cachedFile(entry);
            }
            if (entry == requestedInstall) {
                requestedInstall = null;
                if (file != null) openInstallPreview(entry, file);
                else showError();
            }
            if (metadataPending.remove(entry)) {
                if (file != null) readMetadata(entry, file);
                else completeMetadata();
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
            if (readingHistory) {
                TLRPC.TL_messages_getHistory req = new TLRPC.TL_messages_getHistory();
                req.peer = MessagesController.getInputPeer(channel);
                req.limit = PAGE_SIZE;
                req.offset_id = offset;
                int requestId = getConnectionsManager().sendRequest(req,
                        (response, error) -> AndroidUtilities.runOnUIThread(() -> receivePage(response)));
                getConnectionsManager().bindRequestToGuid(requestId, classGuid);
            } else {
                TLRPC.TL_messages_search req = new TLRPC.TL_messages_search();
                req.peer = MessagesController.getInputPeer(channel);
                req.filter = new TLRPC.TL_inputMessagesFilterDocument();
                req.q = "";
                req.limit = PAGE_SIZE;
                req.offset_id = offset;
                int requestId = getConnectionsManager().sendRequest(req,
                        (response, error) -> AndroidUtilities.runOnUIThread(() -> receivePage(response)));
                getConnectionsManager().bindRequestToGuid(requestId, classGuid);
            }
        }
    }

    private void receivePage(TLObject response) {
        if (destroyed) return;
        loading = false;
        if (!(response instanceof TLRPC.messages_Messages result)) {
            failed = true;
            update();
            return;
        }
        getMessagesController().putChats(result.chats, false);
        getMessagesController().putUsers(result.users, false);
        int nextOffset = offset;
        int before = documents.size();
        for (TLRPC.Message message : result.messages) {
            if (message.id > 0 && (nextOffset == 0 || message.id < nextOffset)) nextOffset = message.id;
            TLRPC.Document normal = MessageObject.getDocument(message);
            if (!readingHistory) addEntry(message, normal);
            if (message.rich_message != null) {
                for (TLRPC.Document doc : message.rich_message.documents) addEntry(message, doc);
            }
        }
        loadedDocuments += result.messages.size();
        boolean end = result.messages.size() < PAGE_SIZE || nextOffset == offset || loadedDocuments >= MAX_DOCUMENTS;
        offset = nextOffset;
        if (end && !readingHistory) {
            readingHistory = true;
            offset = loadedDocuments = 0;
            load();
        } else {
            finished = end;
            if (!finished && before == documents.size()) load();
        }
        pumpMetadata();
        update();
    }

    private void addEntry(TLRPC.Message message, TLRPC.Document doc) {
        if (doc == null || !PythonPluginsEngine.isPluginName(FileLoader.getDocumentFileName(doc)) || !documentIds.add(doc.id)) return;
        Entry entry = new Entry(message, doc);
        documents.add(entry);
        if (doc.size > 0 && doc.size <= MAX_METADATA_FILE) {
            metadataQueue.add(entry);
        }
    }
}
