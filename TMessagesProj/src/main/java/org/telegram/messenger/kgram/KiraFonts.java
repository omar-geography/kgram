package org.telegram.messenger.kgram;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.UUID;
import java.util.WeakHashMap;

import tw.nekomimi.nekogram.helpers.AppRestartHelper;

/** Independent, local font roles. The selected faces are immutable for the life of a process. */
public final class KiraFonts {
    public static final String TITLES = "titles", BODY = "body";
    private static final String PREFS = "kira_fonts";
    private static final long MAX_BYTES = 20 * 1024 * 1024;
    private static final String FILE_PREFIX = "file:";
    public static final String[] PRESET_NAMES = {"Tajawal", "Amiri", "Almarai", "Roboto", "Merriweather"};
    private static final String[] PRESET_ASSETS = {"kira-fonts/Tajawal-Regular.ttf", "kira-fonts/Amiri-Regular.ttf", "kira-fonts/Almarai-Regular.ttf", "fonts/rregular.ttf", "fonts/mw_bold.ttf"};
    private static volatile boolean initialized;
    private static boolean initializing;
    private static Typeface body, titles;
    private static final WeakHashMap<View, Boolean> watched = new WeakHashMap<>();
    private KiraFonts() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static File directory(Context context) {
        return new File(context.getFilesDir(), "kira-fonts");
    }

    private static Typeface fromFile(File file) throws IOException {
        if (!file.isFile() || file.length() < 12 || file.length() > MAX_BYTES) throw new IOException("Invalid font size");
        try (FileInputStream input = new FileInputStream(file)) {
            byte[] magic = new byte[4];
            if (input.read(magic) != 4 || !(magic[0] == 0 && magic[1] == 1 && magic[2] == 0 && magic[3] == 0 ||
                    magic[0] == 'O' && magic[1] == 'T' && magic[2] == 'T' && magic[3] == 'O' ||
                    magic[0] == 't' && magic[1] == 'r' && magic[2] == 'u' && magic[3] == 'e')) {
                throw new IOException("Not a TTF or OTF font");
            }
        }
        Typeface font = Build.VERSION.SDK_INT >= 26 ? new Typeface.Builder(file).build() : Typeface.createFromFile(file);
        if (font == null) throw new IOException("Unreadable font");
        return font;
    }

    private static Typeface load(Context context, String value) {
        try {
            if (value.startsWith("preset:")) {
                int index = Integer.parseInt(value.substring(7));
                if (index >= 0 && index < PRESET_ASSETS.length) return Typeface.createFromAsset(context.getAssets(), PRESET_ASSETS[index]);
            } else if (value.startsWith(FILE_PREFIX)) {
                String name = value.substring(FILE_PREFIX.length());
                if (name.matches("[a-f0-9-]+\\.font")) return fromFile(new File(directory(context), name));
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return null;
    }

    private static synchronized void initialize() {
        if (initialized || initializing) return;
        Context context = ApplicationLoader.applicationContext;
        if (context == null) return;
        initializing = true;
        try {
            SharedPreferences p = prefs(context);
            body = load(context, p.getString(BODY, ""));
            titles = load(context, p.getString(TITLES, ""));
        } catch (RuntimeException ignored) {
            // For example, the isolated widget process cannot read app preferences.
        } finally {
            initialized = true;
            initializing = false;
        }
    }

    public static Typeface body(int style) {
        if (!initialized) initialize();
        return body == null ? null : Typeface.create(body, style);
    }

    public static Typeface title(Typeface fallback) {
        if (!initialized) initialize();
        return titles == null ? fallback : Typeface.create(titles, fallback == null ? Typeface.NORMAL : fallback.getStyle());
    }

    public static Typeface titleBold() {
        Typeface standard = AndroidUtilities.bold();
        if (!initialized) initialize();
        return titles == null ? standard : Typeface.create(titles, Typeface.BOLD);
    }

    public static Typeface titleRegular() {
        Typeface standard = AndroidUtilities.regular();
        if (!initialized) initialize();
        return titles == null ? standard : Typeface.create(titles, Typeface.NORMAL);
    }

    /** Only the normal UI family is replaced; code, icon and specialty fonts stay intact. */
    public static Typeface forAsset(String path) {
        switch (path) {
            case AndroidUtilities.TYPEFACE_ROBOTO_REGULAR: return body(Typeface.NORMAL);
            case AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM:
            case AndroidUtilities.TYPEFACE_ROBOTO_EXTRA_BOLD:
            case AndroidUtilities.TYPEFACE_RCONDENSED_BOLD: return body(Typeface.BOLD);
            case AndroidUtilities.TYPEFACE_RITALIC: return body(Typeface.ITALIC);
            case AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM_ITALIC: return body(Typeface.BOLD_ITALIC);
            default: return null;
        }
    }

    /** Standard Android widgets do not necessarily call AndroidUtilities.getTypeface. */
    public static void applyTextViews(View view) {
        if (view == null || body(Typeface.NORMAL) == null) return;
        if (view instanceof TextView text && !(text.getTransformationMethod() instanceof PasswordTransformationMethod)) {
            Typeface current = text.getTypeface();
            int style = current == null ? Typeface.NORMAL : current.getStyle();
            if (current == null || current.equals(Typeface.defaultFromStyle(style)) || current.equals(Typeface.create("sans-serif", style)) || current.equals(Typeface.create("sans-serif-medium", style))) {
                Typeface replacement = body(style);
                if (!replacement.equals(current)) text.setTypeface(replacement);
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) applyTextViews(group.getChildAt(i));
        }
    }

    public static void watchTextViews(View root) {
        if (root == null || body(Typeface.NORMAL) == null || watched.put(root, Boolean.TRUE) != null) return;
        applyTextViews(root);
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> applyTextViews(root));
    }

    public static String selectedName(Context context, String role) {
        SharedPreferences p = prefs(context);
        if (p.getString(role, "").isEmpty()) return LocaleController.getString(R.string.KiraFontDefault);
        return p.getString(role + "_name", LocaleController.getString(R.string.KiraFontDefault));
    }

    public static Typeface selectedPreview(Context context, String role) {
        SharedPreferences p = prefs(context);
        Typeface selected = load(context, p.getString(role, ""));
        return selected == null && TITLES.equals(role) ? load(context, p.getString(BODY, "")) : selected;
    }

    private static synchronized boolean store(Context context, String role, String value, String label) {
        if (!TITLES.equals(role) && !BODY.equals(role)) return false;
        SharedPreferences p = prefs(context);
        String previous = p.getString(role, "");
        if (!p.edit().putString(role, value).putString(role + "_name", label).commit()) return false;
        if (previous.startsWith(FILE_PREFIX) && !previous.equals(value)) {
            String old = previous.substring(FILE_PREFIX.length());
            if (old.matches("[a-f0-9-]+\\.font")) new File(directory(context), old).delete();
        }
        return true;
    }

    public static void selectPreset(Activity activity, String role, int index, Runnable changed) {
        String value = index < 0 ? "" : "preset:" + index;
        String label = index < 0 ? LocaleController.getString(R.string.KiraFontDefault) : PRESET_NAMES[index];
        if (index >= 0 && load(activity, value) == null || !store(activity, role, value, label)) {
            error(activity);
            return;
        }
        saved(activity, changed);
    }

    public static boolean isFontName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".ttf") || lower.endsWith(".otf");
    }

    private static boolean isFontMime(String mime) {
        if (mime == null) return false;
        return mime.equals("font/ttf") || mime.equals("font/otf") || mime.equals("application/x-font-ttf") || mime.equals("application/x-font-opentype") || mime.equals("application/font-sfnt");
    }

    public static String displayName(Context context, Uri uri) {
        if (uri == null) return "";
        if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
            } catch (Exception ignored) {}
        }
        String value = uri.getLastPathSegment();
        return value == null ? "" : value;
    }

    public static boolean handleIntent(Activity activity, Intent intent) {
        Uri uri = intent.getData();
        if (uri == null || !("content".equals(uri.getScheme()) || "file".equals(uri.getScheme()))) return false;
        String name = displayName(activity, uri);
        if (!isFontName(name) && !isFontMime(intent.getType())) return false;
        showTarget(activity, name, () -> activity.getContentResolver().openInputStream(uri));
        return true;
    }

    public static boolean openFile(Activity activity, File file, String displayName) {
        if (activity == null || !isFontName(displayName) && !isFontName(file.getName())) return false;
        showTarget(activity, isFontName(displayName) ? displayName : file.getName(), () -> new FileInputStream(file));
        return true;
    }

    @FunctionalInterface
    private interface Source { InputStream open() throws IOException; }

    private static void showTarget(Activity activity, String name, Source source) {
        new AlertDialog.Builder(activity)
                .setTitle(LocaleController.getString(R.string.KiraFontApply))
                .setItems(new CharSequence[]{LocaleController.getString(R.string.KiraFontTitles), LocaleController.getString(R.string.KiraFontBody)},
                        (dialog, which) -> importFont(activity, which == 0 ? TITLES : BODY, name, source, null))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null).show();
    }

    public static void importUri(Activity activity, String role, Uri uri, Runnable changed) {
        importFont(activity, role, displayName(activity, uri), () -> activity.getContentResolver().openInputStream(uri), changed);
    }

    private static void importFont(Activity activity, String role, String name, Source source, Runnable changed) {
        Context context = activity.getApplicationContext();
        Utilities.globalQueue.postRunnable(() -> {
            File dir = directory(context);
            File target = new File(dir, UUID.randomUUID() + ".font");
            boolean success = false;
            try {
                if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create font directory");
                try (InputStream input = source.open(); FileOutputStream output = new FileOutputStream(target)) {
                    if (input == null) throw new IOException("Missing font");
                    byte[] buffer = new byte[8192];
                    long size = 0;
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        size += count;
                        if (size > MAX_BYTES) throw new IOException("Font too large");
                        output.write(buffer, 0, count);
                    }
                }
                fromFile(target);
                String label = name == null || name.isEmpty() ? "TTF / OTF" : name;
                success = store(context, role, FILE_PREFIX + target.getName(), label);
            } catch (Exception e) {
                FileLog.e(e);
            }
            if (!success) target.delete();
            boolean result = success;
            AndroidUtilities.runOnUIThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (result) saved(activity, changed); else error(activity);
            });
        });
    }

    private static void error(Activity activity) {
        Toast.makeText(activity, LocaleController.getString(R.string.KiraFontInvalid), Toast.LENGTH_LONG).show();
    }

    private static void saved(Activity activity, Runnable changed) {
        if (changed != null) changed.run();
        new AlertDialog.Builder(activity)
                .setTitle(LocaleController.getString(R.string.KiraFontApply))
                .setMessage(LocaleController.getString(R.string.KiraFontRestartInfo))
                .setPositiveButton(LocaleController.getString(R.string.KiraFontRestart), (d, w) -> AppRestartHelper.triggerRebirth(activity, new Intent(activity, LaunchActivity.class)))
                .setNegativeButton(LocaleController.getString(R.string.Cancel), null).show();
    }
}
