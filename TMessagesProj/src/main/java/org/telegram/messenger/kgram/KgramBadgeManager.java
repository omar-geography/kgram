package org.telegram.messenger.kgram;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Movie;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.DynamicDrawableSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.SvgHelper;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Isolated kgram badge manager ported from Telegyou to NagramXF.
 * Reads badges.json from BADGES_URL, caches JSON and image/SVG assets locally,
 * supports optional color and priority fields, RTL hit-testing/UI, and light/dark themes.
 */
public final class KgramBadgeManager {

    /** Single configurable source URL for badges.json. */
    public static final String BADGES_URL = "https://raw.githubusercontent.com/omar-geography/kgram/master/badges.json";
    private static final String BASE_URL = deriveBaseUrl(BADGES_URL);
    private static final long REFRESH_MS = 30 * 60 * 1000L;
    private static final String PREFS_NAME = "kgram_badges";
    private static final int BADGE_BITMAP_SIZE = 192;

    /** Invisible marker placed after the badge emoji so applyImages can replace it cleanly. */
    public static final char MARK = '\u2063';

    private static volatile Map<Long, String> users = new HashMap<>();
    private static volatile Map<String, String> channels = new HashMap<>();
    private static volatile Map<Long, String> channelIds = new HashMap<>();
    private static volatile Map<String, String> bots = new HashMap<>();
    private static volatile Map<String, String> icons = defaultIcons();
    private static volatile Map<String, String> labels = defaultLabels();
    private static volatile Map<String, String> images = new HashMap<>();
    private static volatile Map<String, String> gifImages = new HashMap<>();
    private static volatile Map<String, String> svgImages = new HashMap<>();
    private static volatile Map<String, String> infos = new HashMap<>();
    private static volatile Map<String, Integer> colors = new HashMap<>();
    private static volatile Map<String, Integer> priorities = new HashMap<>();
    private static volatile Map<String, String> animFiles = new HashMap<>();
    private static volatile Map<String, Integer> animFps = new HashMap<>();

    private static final Map<Long, String> chatBadges = new HashMap<>();
    private static final Map<String, Bitmap> bitmaps = new HashMap<>();
    private static final Map<String, Bitmap> sheets = new HashMap<>();
    private static final Map<String, Movie> movies = new HashMap<>();

    public static volatile boolean animating = false;
    private static final Handler animationHandler = new Handler(Looper.getMainLooper());
    private static volatile boolean animationTickerScheduled = false;
    private static volatile long lastFetch = 0L;
    private static volatile boolean loading = false;
    private static volatile boolean cacheLoaded = false;

    private KgramBadgeManager() {
    }

    private static String deriveBaseUrl(String badgesUrl) {
        if (badgesUrl == null) {
            return "";
        }
        int slash = badgesUrl.lastIndexOf('/');
        return slash >= 0 ? badgesUrl.substring(0, slash + 1) : badgesUrl;
    }

    private static Map<String, String> defaultIcons() {
        Map<String, String> m = new HashMap<>();
        m.put("creator", "\uD83D\uDC51");
        m.put("owner", "\uD83D\uDC51");
        m.put("tester", "\uD83E\uDDEA");
        return m;
    }

    private static Map<String, String> defaultLabels() {
        Map<String, String> m = new HashMap<>();
        m.put("creator", "creator");
        m.put("owner", "owner");
        m.put("tester", "tester");
        return m;
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static File imageFile(String name) {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "kgram_badge_" + name + ".png");
    }

    private static File svgFile(String name) {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "kgram_badge_" + name + ".svg");
    }

    private static File gifFile(String name) {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "kgram_badge_" + name + ".gif");
    }

    private static File animFile(String name) {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "kgram_badge_" + name + "_anim.png");
    }

    private static Integer parseColor(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Color.parseColor(trimmed);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static String pickByPriority(Object value, Map<String, Integer> prioMap) {
        if (value == null) {
            return null;
        }
        if (value instanceof String) {
            String s = ((String) value).trim();
            return s.isEmpty() ? null : s;
        }
        if (value instanceof JSONArray) {
            JSONArray arr = (JSONArray) value;
            String best = null;
            int bestPriority = Integer.MIN_VALUE;
            for (int i = 0; i < arr.length(); i++) {
                String candidate = arr.optString(i, "").trim();
                if (candidate.isEmpty()) {
                    continue;
                }
                Integer p = prioMap.get(candidate);
                int score = p != null ? p : 0;
                if (best == null || score > bestPriority) {
                    best = candidate;
                    bestPriority = score;
                }
            }
            return best;
        }
        return null;
    }

    private static void parse(String json) {
        try {
            JSONObject root = new JSONObject(json);
            Map<String, String> newIcons = defaultIcons();
            Map<String, String> newLabels = defaultLabels();
            Map<String, String> newImages = new HashMap<>();
            Map<String, String> newGifImages = new HashMap<>();
            Map<String, String> newSvgImages = new HashMap<>();
            Map<String, String> newInfos = new HashMap<>();
            Map<String, Integer> newColors = new HashMap<>();
            Map<String, Integer> newPriorities = new HashMap<>();
            Map<String, String> newAnims = new HashMap<>();
            Map<String, Integer> newFps = new HashMap<>();

            JSONObject b = root.optJSONObject("badges");
            if (b != null) {
                Iterator<String> it = b.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject o = b.optJSONObject(k);
                    if (o == null) {
                        continue;
                    }
                    newIcons.put(k, o.optString("icon", "*"));
                    newLabels.put(k, o.optString("label", k));
                    String img = o.optString("image", "").trim();
                    if (!img.isEmpty()) {
                        if (isGifPath(img)) {
                            newGifImages.put(k, img);
                        } else {
                            newImages.put(k, img);
                        }
                    }
                    String gif = o.optString("gif", "").trim();
                    if (!gif.isEmpty()) {
                        newGifImages.put(k, gif);
                    }
                    String svg = o.optString("svg", "").trim();
                    if (!svg.isEmpty()) {
                        newSvgImages.put(k, svg);
                    }
                    String anim = o.optString("anim", "").trim();
                    if (!anim.isEmpty()) {
                        newAnims.put(k, anim);
                        newFps.put(k, o.optInt("fps", 15));
                    }
                    String info = o.optString("info", "").trim();
                    if (!info.isEmpty()) {
                        newInfos.put(k, info);
                    }
                    Integer c = parseColor(o.optString("color", null));
                    if (c != null) {
                        newColors.put(k, c);
                    }
                    if (o.has("priority") && !o.isNull("priority")) {
                        newPriorities.put(k, o.optInt("priority", 0));
                    }
                }
            }

            Map<Long, String> newUsers = new HashMap<>();
            JSONObject u = root.optJSONObject("users");
            if (u != null) {
                Iterator<String> it = u.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    try {
                        long uid = Long.parseLong(k.trim());
                        String badge = pickByPriority(u.opt(k), newPriorities);
                        if (badge != null) {
                            newUsers.put(uid, badge);
                        }
                    } catch (Exception ignored) {
                    }
                }
            }

            Map<String, String> newChannels = new HashMap<>();
            Map<Long, String> newChannelIds = new HashMap<>();
            JSONObject chObj = root.optJSONObject("channels");
            if (chObj != null) {
                Iterator<String> it2 = chObj.keys();
                while (it2.hasNext()) {
                    String k2 = it2.next();
                    String badge = pickByPriority(chObj.opt(k2), newPriorities);
                    if (badge != null) {
                        String channelKey = k2.trim();
                        if (channelKey.startsWith("@")) {
                            channelKey = channelKey.substring(1);
                        }
                        newChannels.put(channelKey.toLowerCase(Locale.ROOT), badge);
                        try {
                            String rawId = channelKey.startsWith("-100") ? channelKey.substring(4) : channelKey;
                            long channelId = Long.parseLong(rawId);
                            if (channelId != 0) {
                                newChannelIds.put(Math.abs(channelId), badge);
                            }
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }

            Map<String, String> newBots = new HashMap<>();
            JSONObject botObj = root.optJSONObject("bots");
            if (botObj != null) {
                Iterator<String> keys = botObj.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    String badge = pickByPriority(botObj.opt(key), newPriorities);
                    if (badge != null) {
                        newBots.put(key.trim().toLowerCase(Locale.ROOT), badge);
                    }
                }
            }

            icons = newIcons;
            labels = newLabels;
            images = newImages;
            gifImages = newGifImages;
            svgImages = newSvgImages;
            infos = newInfos;
            colors = newColors;
            priorities = newPriorities;
            animFiles = newAnims;
            animFps = newFps;
            users = newUsers;
            channels = newChannels;
            channelIds = newChannelIds;
            bots = newBots;
            synchronized (chatBadges) {
                chatBadges.clear();
            }
            synchronized (bitmaps) {
                bitmaps.clear();
            }
            synchronized (movies) {
                movies.clear();
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private static String resolveAssetUrl(String path) {
        if (path == null) {
            return "";
        }
        String trimmed = path.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return BASE_URL + trimmed;
    }

    private static boolean isGifPath(String path) {
        int query = path.indexOf('?');
        String cleanPath = query >= 0 ? path.substring(0, query) : path;
        return cleanPath.toLowerCase(Locale.ROOT).endsWith(".gif");
    }

    private static boolean download(String urlStr, File dest) {
        HttpURLConnection c = null;
        try {
            String sep = urlStr.indexOf('?') >= 0 ? "&" : "?";
            c = (HttpURLConnection) new URL(urlStr + sep + "t=" + System.currentTimeMillis()).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            if (c.getResponseCode() != 200) {
                return false;
            }
            File tmp = new File(dest.getPath() + ".tmp");
            try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) {
                    out.write(buf, 0, r);
                }
            }
            if (dest.exists()) {
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
            }
            return tmp.renameTo(dest);
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (c != null) {
                c.disconnect();
            }
        }
    }

    private static void refreshAsync() {
        if (loading) {
            return;
        }
        loading = true;
        new Thread(() -> {
            boolean ok = false;
            HttpURLConnection c = null;
            try {
                String sep = BADGES_URL.indexOf('?') >= 0 ? "&" : "?";
                c = (HttpURLConnection) new URL(BADGES_URL + sep + "t=" + System.currentTimeMillis()).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                if (c.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = r.readLine()) != null) {
                            sb.append(line).append('\n');
                        }
                    }
                    String json = sb.toString();
                    parse(json);
                    prefs().edit().putString("json", json).apply();
                    ok = true;

                    for (Map.Entry<String, String> ae : animFiles.entrySet()) {
                        if (download(resolveAssetUrl(ae.getValue()), animFile(ae.getKey()))) {
                            synchronized (sheets) {
                                sheets.remove(ae.getKey());
                            }
                        }
                    }
                    for (Map.Entry<String, String> ge : gifImages.entrySet()) {
                        if (download(resolveAssetUrl(ge.getValue()), gifFile(ge.getKey()))) {
                            synchronized (movies) {
                                movies.remove(ge.getKey());
                            }
                            synchronized (bitmaps) {
                                bitmaps.remove(ge.getKey());
                            }
                        }
                    }
                    for (Map.Entry<String, String> e : svgImages.entrySet()) {
                        if (download(resolveAssetUrl(e.getValue()), svgFile(e.getKey()))) {
                            synchronized (bitmaps) {
                                bitmaps.remove(e.getKey());
                            }
                        }
                    }
                    for (Map.Entry<String, String> e : images.entrySet()) {
                        if (download(resolveAssetUrl(e.getValue()), imageFile(e.getKey()))) {
                            synchronized (bitmaps) {
                                bitmaps.remove(e.getKey());
                            }
                        }
                    }
                    notifyBadgesChanged();
                    startAnimationTicker();
                }
            } catch (Throwable ignored) {
            } finally {
                if (c != null) {
                    c.disconnect();
                }
                lastFetch = ok ? System.currentTimeMillis() : System.currentTimeMillis() - REFRESH_MS + 120000L;
                loading = false;
            }
        }, "kgram-badges").start();
    }

    private static boolean hasDownloadedAnimationAssets() {
        for (String badge : gifImages.keySet()) {
            if (gifFile(badge).exists()) {
                return true;
            }
        }
        for (String badge : animFiles.keySet()) {
            if (animFile(badge).exists()) {
                return true;
            }
        }
        return false;
    }

    private static void notifyBadgesChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                int mask = MessagesController.UPDATE_MASK_NAME
                        | MessagesController.UPDATE_MASK_CHAT_NAME
                        | MessagesController.UPDATE_MASK_CHAT;
                NotificationCenter.getInstance(UserConfig.selectedAccount)
                        .postNotificationName(NotificationCenter.updateInterfaces, mask);
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    private static final Runnable animationTicker = new Runnable() {
        @Override
        public void run() {
            if (!hasDownloadedAnimationAssets()) {
                animationTickerScheduled = false;
                animating = false;
                return;
            }
            animating = true;
            long delay = 1000L;
            if (!ApplicationLoader.mainInterfacePaused) {
                try {
                    int mask = MessagesController.UPDATE_MASK_NAME
                            | MessagesController.UPDATE_MASK_CHAT_NAME
                            | MessagesController.UPDATE_MASK_CHAT;
                    NotificationCenter.getInstance(UserConfig.selectedAccount)
                            .postNotificationName(NotificationCenter.updateInterfaces, mask);
                } catch (Throwable t) {
                    FileLog.e(t);
                }
                delay = 120L;
            }
            animationHandler.postDelayed(this, delay);
        }
    };

    private static void startAnimationTicker() {
        AndroidUtilities.runOnUIThread(() -> {
            if (!hasDownloadedAnimationAssets()) {
                animationHandler.removeCallbacks(animationTicker);
                animationTickerScheduled = false;
                animating = false;
                return;
            }
            animating = true;
            if (!animationTickerScheduled) {
                animationTickerScheduled = true;
                animationHandler.post(animationTicker);
            }
        });
    }

    private static synchronized void ensureLoaded() {
        if (ApplicationLoader.applicationContext == null) {
            return;
        }
        if (!cacheLoaded) {
            cacheLoaded = true;
            try {
                String saved = prefs().getString("json", null);
                if (saved != null) {
                    parse(saved);
                    startAnimationTicker();
                }
            } catch (Throwable ignored) {
            }
        }
        if (System.currentTimeMillis() - lastFetch > REFRESH_MS) {
            lastFetch = System.currentTimeMillis();
            refreshAsync();
        }
    }

    public static void forceRefresh() {
        lastFetch = 0L;
        ensureLoaded();
    }

    public static String badgeOf(long userId) {
        try {
            ensureLoaded();
            if (userId < 0) {
                synchronized (chatBadges) {
                    return chatBadges.get(-userId);
                }
            }
            String badge = users.get(userId);
            if (badge != null || bots.isEmpty()) {
                return badge;
            }
            // Names and badge taps use the active account's cached Telegram user.
            TLRPC.User user = MessagesController.getInstance(UserConfig.selectedAccount).getUser(userId);
            return botBadgeOf(user);
        } catch (Throwable t) {
            return null;
        }
    }

    private static String botBadgeOf(TLRPC.User user) {
        if (user == null || !user.bot || bots.isEmpty()) {
            return null;
        }
        String username = UserObject.getPublicUsername(user);
        return username == null ? null : bots.get(username.toLowerCase(Locale.ROOT));
    }

    public static String iconOf(String badge) {
        String s = icons.get(badge);
        return s == null ? "" : s;
    }

    public static String labelOf(String badge) {
        String s = labels.get(badge);
        return s == null ? badge : s;
    }

    public static String infoOf(String badge) {
        String s = infos.get(badge);
        return s == null ? "" : s;
    }

    public static Integer colorOf(String badge) {
        return colors.get(badge);
    }

    public static int priorityOf(String badge) {
        Integer p = priorities.get(badge);
        return p == null ? 0 : p;
    }

    private static boolean hasAsset(String badge) {
        return images.containsKey(badge) || gifImages.containsKey(badge) || svgImages.containsKey(badge);
    }

    private static boolean looksLikeSvg(File f) {
        if (f == null || !f.exists()) {
            return false;
        }
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] head = new byte[1024];
            int n = in.read(head);
            if (n <= 0) {
                return false;
            }
            String h = new String(head, 0, n, StandardCharsets.UTF_8);
            return h.contains("<svg") || h.contains("<?xml");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Bitmap decodeSvg(File f) {
        if (f == null || !f.exists()) {
            return null;
        }
        try {
            return SvgHelper.getBitmap(f, BADGE_BITMAP_SIZE, BADGE_BITMAP_SIZE, false);
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    private static Bitmap decodeBitmap(String name) {
        File svg = svgFile(name);
        if (svg.exists()) {
            Bitmap b = decodeSvg(svg);
            if (b != null) {
                return b;
            }
        }
        File png = imageFile(name);
        if (png.exists()) {
            if (looksLikeSvg(png)) {
                Bitmap b = decodeSvg(png);
                if (b != null) {
                    return b;
                }
            }
            try {
                return BitmapFactory.decodeFile(png.getPath());
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
        Movie movie = movieOf(name);
        if (movie != null) {
            int width = movie.width();
            int height = movie.height();
            if (width > 0 && height > 0) {
                Bitmap frame = Bitmap.createBitmap(BADGE_BITMAP_SIZE, BADGE_BITMAP_SIZE, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(frame);
                float scale = Math.min((float) BADGE_BITMAP_SIZE / width, (float) BADGE_BITMAP_SIZE / height);
                canvas.scale(scale, scale);
                movie.setTime(0);
                movie.draw(canvas, (BADGE_BITMAP_SIZE / scale - width) / 2f, (BADGE_BITMAP_SIZE / scale - height) / 2f);
                return frame;
            }
        }
        return null;
    }

    private static Movie movieOf(String name) {
        if (!gifImages.containsKey(name)) {
            return null;
        }
        synchronized (movies) {
            Movie cached = movies.get(name);
            if (cached != null) {
                return cached;
            }
            File file = gifFile(name);
            if (!file.exists()) {
                return null;
            }
            try (InputStream in = new FileInputStream(file)) {
                Movie decoded = Movie.decodeStream(in);
                if (decoded != null) {
                    movies.put(name, decoded);
                }
                return decoded;
            } catch (Throwable t) {
                FileLog.e(t);
                return null;
            }
        }
    }

    private static Bitmap normalizeBadge(Bitmap src) {
        if (src == null) {
            return null;
        }
        try {
            int w = src.getWidth();
            int h = src.getHeight();
            if (w <= 0 || h <= 0) {
                return src;
            }
            int[] px = new int[w * h];
            src.getPixels(px, 0, w, 0, 0, w, h);
            int minX = w;
            int minY = h;
            int maxX = -1;
            int maxY = -1;
            for (int y = 0; y < h; y++) {
                int row = y * w;
                for (int x = 0; x < w; x++) {
                    if ((px[row + x] >>> 24) > 16) {
                        if (x < minX) minX = x;
                        if (x > maxX) maxX = x;
                        if (y < minY) minY = y;
                        if (y > maxY) maxY = y;
                    }
                }
            }
            if (maxX < 0) {
                return src;
            }
            int cw = maxX - minX + 1;
            int ch = maxY - minY + 1;
            float k = Math.min((float) BADGE_BITMAP_SIZE / cw, (float) BADGE_BITMAP_SIZE / ch);
            int nw = Math.max(1, Math.round(cw * k));
            int nh = Math.max(1, Math.round(ch * k));
            int left = (BADGE_BITMAP_SIZE - nw) / 2;
            int top = (BADGE_BITMAP_SIZE - nh) / 2;
            Bitmap out = Bitmap.createBitmap(BADGE_BITMAP_SIZE, BADGE_BITMAP_SIZE, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint pt = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            c.drawBitmap(src, new Rect(minX, minY, maxX + 1, maxY + 1), new Rect(left, top, left + nw, top + nh), pt);
            return out;
        } catch (Throwable t) {
            return src;
        }
    }

    private static Bitmap bitmapOf(String name) {
        if (name == null || ApplicationLoader.applicationContext == null) {
            return null;
        }
        synchronized (bitmaps) {
            Bitmap cached = bitmaps.get(name);
            if (cached != null && !cached.isRecycled()) {
                return cached;
            }
            Bitmap decoded = normalizeBadge(decodeBitmap(name));
            if (decoded != null) {
                bitmaps.put(name, decoded);
            }
            return decoded;
        }
    }

    /** Appends the badge icon (plus invisible MARK if a bitmap/SVG asset is ready) to a user name. */
    public static String decorate(long userId, String name) {
        if (name == null || userId == 0) {
            return name;
        }
        try {
            return decorateWithBadge(badgeOf(userId), name);
        } catch (Throwable t) {
            return name;
        }
    }

    /** Use the available user object so bot usernames work before the user is cached. */
    public static String decorate(TLRPC.User user, String name) {
        if (user == null || name == null) {
            return name;
        }
        try {
            ensureLoaded();
            String badge = users.get(user.id);
            return decorateWithBadge(badge != null ? badge : botBadgeOf(user), name);
        } catch (Throwable t) {
            return name;
        }
    }

    private static String decorateWithBadge(String badge, String name) {
        try {
            if (badge == null) {
                return name;
            }
            String icon = icons.get(badge);
            if (icon == null || icon.isEmpty()) {
                return name;
            }
            boolean hasImage = hasAsset(badge) && bitmapOf(badge) != null;
            return name + " " + icon + (hasImage ? String.valueOf(MARK) : "");
        } catch (Throwable t) {
            return name;
        }
    }

    /** Appends the badge icon (checks both svgImages and images) to a channel/group title. */
    public static String decorateChat(TLRPC.Chat chat, String title) {
        if (chat == null || title == null) {
            return title;
        }
        try {
            ensureLoaded();
            String un = ChatObject.getPublicUsername(chat);
            String badge = null;
            if (un != null && !un.isEmpty()) {
                if (un.startsWith("@")) {
                    un = un.substring(1);
                }
                badge = channels.get(un.toLowerCase(Locale.ROOT));
            }
            if (badge == null) {
                badge = channelIds.get(Math.abs(chat.id));
            }
            if (badge == null) {
                return title;
            }
            String icon = icons.get(badge);
            if (icon == null || icon.isEmpty()) {
                return title;
            }
            synchronized (chatBadges) {
                chatBadges.put(chat.id, badge);
            }
            boolean hasImage = hasAsset(badge) && bitmapOf(badge) != null;
            return title + " " + icon + (hasImage ? String.valueOf(MARK) : "");
        } catch (Throwable t) {
            return title;
        }
    }

    /** Replaces badge emoji + MARK sequences with inline KgramBadgeSpan drawables. */
    public static CharSequence applyImages(CharSequence cs, Paint.FontMetricsInt fm) {
        if (cs == null || cs.length() < 2 || TextUtils.indexOf(cs, MARK) < 0) {
            return cs;
        }
        try {
            if (images.isEmpty() && gifImages.isEmpty() && svgImages.isEmpty()) {
                return stripMark(cs);
            }
            Spannable sp = cs instanceof Spannable ? (Spannable) cs : new SpannableStringBuilder(cs);
            int size = fm != null ? Math.abs(fm.descent - fm.ascent) : AndroidUtilities.dp(18);
            if (size <= 0) {
                size = AndroidUtilities.dp(18);
            }
            int badgeSize = (int) (size * 0.9f);
            int n = sp.length();
            for (int i = 0; i < n; i++) {
                if (sp.charAt(i) != MARK) {
                    continue;
                }
                for (Map.Entry<String, String> e : icons.entrySet()) {
                    String icon = e.getValue();
                    if (icon == null || icon.isEmpty()) {
                        continue;
                    }
                    int start = i - icon.length();
                    if (start < 0 || !icon.equals(sp.subSequence(start, i).toString())) {
                        continue;
                    }
                    Bitmap bmp = bitmapOf(e.getKey());
                    if (bmp == null) {
                        continue;
                    }
                    Drawable d = makeDrawable(e.getKey(), bmp);
                    Integer tint = colors.get(e.getKey());
                    if (tint != null && !svgImages.containsKey(e.getKey())) {
                        d.setColorFilter(tint, PorterDuff.Mode.SRC_IN);
                    }
                    d.setBounds(0, 0, badgeSize, badgeSize);
                    DynamicDrawableSpan[] old = sp.getSpans(start, i + 1, DynamicDrawableSpan.class);
                    for (DynamicDrawableSpan span : old) {
                        sp.removeSpan(span);
                    }
                    sp.setSpan(new KgramBadgeSpan(d), start, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    break;
                }
            }
            return sp;
        } catch (Throwable t) {
            return stripMark(cs);
        }
    }

    /** Safely removes invisible MARK characters for plain-text surfaces such as notifications. */
    public static CharSequence stripMark(CharSequence cs) {
        if (cs == null || TextUtils.indexOf(cs, MARK) < 0) {
            return cs;
        }
        try {
            if (cs instanceof Spannable) {
                SpannableStringBuilder sb = new SpannableStringBuilder(cs);
                for (int i = sb.length() - 1; i >= 0; i--) {
                    if (sb.charAt(i) == MARK) {
                        sb.delete(i, i + 1);
                    }
                }
                return sb;
            }
            return cs.toString().replace(String.valueOf(MARK), "");
        } catch (Throwable t) {
            return cs;
        }
    }

    /** Null-safe helper for NotificationsController: strips MARK cleanly and never throws NPE. */
    public static CharSequence sanitizeNotificationText(CharSequence cs) {
        if (cs == null) {
            return null;
        }
        return stripMark(cs);
    }

    /** Null-safe helper for NotificationsController: applies badge drawable safely or strips MARK. */
    public static CharSequence applyForNotification(CharSequence cs) {
        if (cs == null) {
            return null;
        }
        try {
            CharSequence stripped = stripMark(cs);
            return stripped == null ? "" : stripped;
        } catch (Throwable t) {
            return cs;
        }
    }

    /** Convenience overload matching kgram's legacy hitBadge signature. */
    public static boolean hitBadge(long userId, CharSequence text, Paint paint, float x, int paddingLeft) {
        return hitBadge(userId, text, paint, x, paddingLeft, 0, 0, LocaleController.isRTL);
    }

    /** RTL-aware hit test for tapping the badge inside a profile name view. */
    public static boolean hitBadge(long userId, CharSequence text, Paint paint, float x, int paddingLeft, int paddingRight, int viewWidth, boolean isRtl) {
        try {
            String badge = badgeOf(userId);
            if (badge == null || text == null || paint == null || infoOf(badge).isEmpty()) {
                return false;
            }
            String icon = icons.get(badge);
            if (icon == null || icon.isEmpty()) {
                return false;
            }
            String str = text.toString();
            int start = str.lastIndexOf(icon);
            if (start < 0) {
                return false;
            }
            int end = start + icon.length();
            if (end < str.length() && str.charAt(end) == MARK) {
                end++;
            }
            float tol = AndroidUtilities.dp(24);
            float totalWidth = paint.measureText(str);
            float beforeWidth = paint.measureText(str, 0, start);
            float badgeWidth = paint.measureText(str, start, Math.min(end, str.length()));
            float x0;
            float x1;
            if (isRtl && viewWidth > 0) {
                float textStartRight = viewWidth - paddingRight - totalWidth;
                x0 = textStartRight;
                x1 = textStartRight + badgeWidth;
                if (start > 0 && end < str.length()) {
                    float fromRight = paint.measureText(str, end, str.length());
                    x1 = viewWidth - paddingRight - fromRight;
                    x0 = x1 - badgeWidth;
                }
            } else {
                x0 = paddingLeft + beforeWidth;
                x1 = x0 + badgeWidth;
            }
            return x >= x0 - tol && x <= x1 + tol;
        } catch (Throwable t) {
            return false;
        }
    }

    private static int resolveThemedColor(int key, int fallback) {
        try {
            return Theme.getColor(key);
        } catch (Throwable t) {
            return fallback;
        }
    }

    /** Shows a theme-aware, RTL-aware floating info bubble for the user's or channel's badge. */
    public static void showInfo(Context ctx, long userId) {
        try {
            String badge = badgeOf(userId);
            if (badge == null) {
                return;
            }
            String info = infoOf(badge);
            if (info.isEmpty()) {
                return;
            }
            Context c = ctx;
            while (c instanceof ContextWrapper && !(c instanceof Activity)) {
                c = ((ContextWrapper) c).getBaseContext();
            }
            if (!(c instanceof Activity)) {
                return;
            }
            final Activity activity = (Activity) c;
            final ViewGroup root = activity.findViewById(android.R.id.content);
            if (root == null) {
                return;
            }
            View previous = root.findViewWithTag("kgram_badge_bubble");
            if (previous != null) {
                previous.animate().cancel();
                root.removeView(previous);
            }

            boolean dark = Theme.isCurrentThemeDark();
            int bgColor = resolveThemedColor(Theme.key_dialogBackground, dark ? 0xFF212126 : 0xFFFFFFFF);
            int textColor = resolveThemedColor(Theme.key_dialogTextBlack, dark ? 0xFFFFFFFF : 0xFF1A1A1A);
            int strokeColor = resolveThemedColor(Theme.key_divider, dark ? 0x33FFFFFF : 0x22000000);
            Integer badgeColor = colors.get(badge);

            final LinearLayout bubble = new LinearLayout(activity);
            bubble.setTag("kgram_badge_bubble");
            bubble.setOrientation(LinearLayout.HORIZONTAL);
            bubble.setGravity(Gravity.CENTER_VERTICAL);
            bubble.setLayoutDirection(LocaleController.isRTL ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(bgColor);
            bg.setCornerRadius(AndroidUtilities.dp(20));
            bg.setStroke(AndroidUtilities.dp(1), badgeColor != null ? badgeColor : strokeColor);
            bubble.setBackground(bg);
            bubble.setElevation(AndroidUtilities.dp(6));
            bubble.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10), AndroidUtilities.dp(18), AndroidUtilities.dp(10));

            Bitmap bmp = hasAsset(badge) ? bitmapOf(badge) : null;
            if (bmp != null) {
                ImageView iconView = new ImageView(activity);
                iconView.setImageBitmap(bmp);
                if (badgeColor != null && !svgImages.containsKey(badge)) {
                    iconView.setColorFilter(badgeColor, PorterDuff.Mode.SRC_IN);
                }
                bubble.addView(iconView, new LinearLayout.LayoutParams(AndroidUtilities.dp(32), AndroidUtilities.dp(32)));
            } else {
                TextView emojiView = new TextView(activity);
                emojiView.setText(iconOf(badge));
                emojiView.setTextSize(24);
                bubble.addView(emojiView);
            }

            TextView textView = new TextView(activity);
            textView.setText(info);
            textView.setTextColor(textColor);
            textView.setTextSize(15);
            textView.setMaxLines(3);
            textView.setTextDirection(LocaleController.isRTL ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LOCALE);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tp.setMarginStart(AndroidUtilities.dp(12));
            bubble.addView(textView, tp);

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin = AndroidUtilities.dp(96);
            lp.setMarginStart(AndroidUtilities.dp(16));
            lp.setMarginEnd(AndroidUtilities.dp(16));
            root.addView(bubble, lp);

            final float offset = AndroidUtilities.dp(220);
            bubble.setTranslationY(offset);
            bubble.setAlpha(0f);
            bubble.animate().translationY(0f).alpha(1f).setDuration(250).start();
            bubble.postDelayed(() -> bubble.animate().translationY(offset).alpha(0f).setDuration(250).withEndAction(() -> {
                if (bubble.getParent() == root) {
                    root.removeView(bubble);
                }
            }).start(), 2250);
        } catch (Throwable ignored) {
        }
    }

    private static Bitmap sheetOf(String name) {
        synchronized (sheets) {
            Bitmap b = sheets.get(name);
            if (b != null && !b.isRecycled()) {
                return b;
            }
            File f = animFile(name);
            if (!f.exists()) {
                return null;
            }
            b = BitmapFactory.decodeFile(f.getPath());
            if (b != null && b.getHeight() > 0 && b.getWidth() >= b.getHeight() * 2) {
                sheets.put(name, b);
                return b;
            }
            return null;
        }
    }

    public static boolean isAnimated(long id) {
        try {
            String b = badgeOf(id);
            return b != null && ((gifImages.containsKey(b) && gifFile(b).exists())
                    || (animFiles.containsKey(b) && sheetOf(b) != null));
        } catch (Throwable t) {
            return false;
        }
    }

    private static Drawable makeDrawable(String name, Bitmap staticBmp) {
        try {
            Movie movie = movieOf(name);
            if (movie != null) {
                return new GifDrawable(movie);
            }
            if (animFiles.containsKey(name)) {
                Bitmap sheet = sheetOf(name);
                if (sheet != null) {
                    Integer fps = animFps.get(name);
                    return new SheetDrawable(sheet, fps == null ? 15 : fps);
                }
            }
        } catch (Throwable ignored) {
        }
        return new BitmapDrawable(ApplicationLoader.applicationContext.getResources(), staticBmp);
    }

    private static final class GifDrawable extends Drawable {
        private final Movie movie;
        private final long startedAt = SystemClock.uptimeMillis();

        GifDrawable(Movie movie) {
            this.movie = movie;
        }

        @Override
        public void draw(Canvas canvas) {
            int width = movie.width();
            int height = movie.height();
            if (width <= 0 || height <= 0) {
                return;
            }
            int duration = Math.max(1, movie.duration());
            movie.setTime((int) ((SystemClock.uptimeMillis() - startedAt) % duration));
            Rect bounds = getBounds();
            float scale = Math.min((float) bounds.width() / width, (float) bounds.height() / height);
            float left = bounds.left + (bounds.width() - width * scale) / 2f;
            float top = bounds.top + (bounds.height() - height * scale) / 2f;
            canvas.save();
            canvas.translate(left, top);
            canvas.scale(scale, scale);
            movie.draw(canvas, 0, 0);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class SheetDrawable extends Drawable {
        private final Bitmap sheet;
        private final int frames;
        private final int fw;
        private final int frameMs;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Rect src = new Rect();

        SheetDrawable(Bitmap sheet, int fps) {
            this.sheet = sheet;
            this.fw = sheet.getHeight();
            this.frames = Math.max(1, sheet.getWidth() / this.fw);
            this.frameMs = 1000 / Math.max(1, fps);
        }

        @Override
        public void draw(Canvas canvas) {
            int idx = animating ? (int) ((SystemClock.uptimeMillis() / frameMs) % frames) : 0;
            src.set(idx * fw, 0, (idx + 1) * fw, fw);
            canvas.drawBitmap(sheet, src, getBounds(), paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
