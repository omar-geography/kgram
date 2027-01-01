package org.telegram.messenger;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Stores hidden-chat settings and credentials independently for each account. */
public final class TelegyouHiddenChats {
    private static final String PREFS_NAME = "kiragram_hidden_chats";
    private static final int PBKDF2_ITERATIONS = 120000;
    private static final int SALT_BYTES = 16;
    private static final int KEY_BITS = 256;
    private static final String PBKDF2_SHA256 = "PBKDF2WithHmacSHA256";
    private static final String PBKDF2_SHA1 = "PBKDF2WithHmacSHA1";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<Integer> UNLOCKED_ACCOUNTS = new HashSet<>();

    private TelegyouHiddenChats() {
    }

    private static SharedPreferences preferences() {
        Context context = ApplicationLoader.applicationContext;
        return context == null ? null : context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static String key(String name, int account) {
        return name + "_" + account;
    }

    private static String encode(byte[] value) {
        return Base64.encodeToString(value, Base64.NO_WRAP);
    }

    private static byte[] decode(String value) {
        if (value == null || value.length() == 0) {
            return null;
        }
        try {
            return Base64.decode(value, Base64.NO_WRAP);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static final class Credential {
        final String algorithm;
        final String salt;
        final String hash;

        Credential(String algorithm, byte[] salt, byte[] hash) {
            this.algorithm = algorithm;
            this.salt = encode(salt);
            this.hash = encode(hash);
        }
    }

    private static Credential createCredential(String secret) {
        if (secret == null || secret.length() == 0) {
            return null;
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        String algorithm = PBKDF2_SHA256;
        byte[] hash;
        try {
            hash = derive(secret, salt, algorithm);
        } catch (NoSuchAlgorithmException unavailable) {
            algorithm = PBKDF2_SHA1;
            try {
                hash = derive(secret, salt, algorithm);
            } catch (Exception failure) {
                return null;
            }
        } catch (Exception failure) {
            return null;
        }
        return new Credential(algorithm, salt, hash);
    }

    private static byte[] derive(String secret, byte[] salt, String algorithm) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(secret.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS);
        try {
            return SecretKeyFactory.getInstance(algorithm).generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    private static boolean verifyCredential(SharedPreferences prefs, String prefix, int account, String value) {
        if (prefs == null || value == null) {
            return false;
        }
        String expectedText = prefs.getString(key(prefix + "_hash", account), null);
        String saltText = prefs.getString(key(prefix + "_salt", account), null);
        String algorithm = prefs.getString(key(prefix + "_algorithm", account), null);
        byte[] expected = decode(expectedText);
        byte[] salt = decode(saltText);
        if (expected == null || salt == null || algorithm == null) {
            return false;
        }
        try {
            byte[] actual = derive(value, salt, algorithm);
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception ignored) {
            return false;
        }
    }

    private static void storeCredential(SharedPreferences.Editor editor, String prefix, int account, Credential credential) {
        editor.putString(key(prefix + "_algorithm", account), credential.algorithm);
        editor.putString(key(prefix + "_salt", account), credential.salt);
        editor.putString(key(prefix + "_hash", account), credential.hash);
    }

    private static Set<String> readHiddenStrings(SharedPreferences prefs, int account) {
        if (prefs == null) {
            return new HashSet<>();
        }
        Set<String> stored = prefs.getStringSet(key("hidden_dialogs", account), Collections.<String>emptySet());
        return stored == null ? new HashSet<String>() : new HashSet<>(stored);
    }

    public static synchronized boolean hasPasscode(int account) {
        SharedPreferences prefs = preferences();
        return prefs != null
                && decode(prefs.getString(key("pin_hash", account), null)) != null
                && decode(prefs.getString(key("pin_salt", account), null)) != null
                && prefs.getString(key("pin_algorithm", account), null) != null;
    }

    public static synchronized boolean isConfigured(int account) {
        SharedPreferences prefs = preferences();
        return hasPasscode(account)
                && prefs != null
                && prefs.getString(key("recovery_question", account), null) != null
                && prefs.getString(key("recovery_question", account), "").trim().length() > 0
                && decode(prefs.getString(key("recovery_hash", account), null)) != null
                && decode(prefs.getString(key("recovery_salt", account), null)) != null
                && prefs.getString(key("recovery_algorithm", account), null) != null;
    }

    public static synchronized int getHiddenCount(int account) {
        return getHiddenDialogs(account).size();
    }

    public static synchronized boolean isHidden(int account, long dialogId) {
        return readHiddenStrings(preferences(), account).contains(Long.toString(dialogId));
    }

    public static synchronized boolean isDialogVisible(int account, long dialogId) {
        return !isHidden(account, dialogId) || isUnlocked(account);
    }

    /** Returns a detached copy; callers cannot mutate the stored preference set. */
    public static synchronized Set<Long> getHiddenDialogs(int account) {
        Set<Long> result = new HashSet<>();
        for (String value : readHiddenStrings(preferences(), account)) {
            try {
                result.add(Long.parseLong(value));
            } catch (NumberFormatException ignored) {
                // Ignore malformed values while preserving the stored set until it is next edited.
            }
        }
        return result;
    }

    public static synchronized void setHidden(int account, long dialogId, boolean hidden) {
        SharedPreferences prefs = preferences();
        if (prefs == null) {
            return;
        }
        Set<String> dialogs = readHiddenStrings(prefs, account);
        String id = Long.toString(dialogId);
        if (hidden) {
            dialogs.add(id);
        } else {
            dialogs.remove(id);
        }
        prefs.edit().putStringSet(key("hidden_dialogs", account), new HashSet<>(dialogs)).apply();
    }

    public static synchronized boolean isUnlocked(int account) {
        return UNLOCKED_ACCOUNTS.contains(account);
    }

    public static synchronized void unlock(int account) {
        UNLOCKED_ACCOUNTS.add(account);
    }

    public static synchronized void lockAll() {
        UNLOCKED_ACCOUNTS.clear();
    }

    public static synchronized void lock(int account) {
        UNLOCKED_ACCOUNTS.remove(account);
    }

    public static synchronized boolean verifyPin(int account, String pin) {
        return verifyCredential(preferences(), "pin", account, pin);
    }

    public static synchronized void configure(int account, String pin, String question, String answer) {
        if (!isValidPin(pin) || question == null || question.trim().length() == 0 || answer == null) {
            return;
        }
        String normalizedAnswer = normalizeAnswer(answer);
        if (normalizedAnswer.length() == 0) {
            return;
        }
        Credential pinCredential = createCredential(pin);
        Credential recoveryCredential = createCredential(normalizedAnswer);
        SharedPreferences prefs = preferences();
        if (pinCredential == null || recoveryCredential == null || prefs == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        storeCredential(editor, "pin", account, pinCredential);
        storeCredential(editor, "recovery", account, recoveryCredential);
        editor.putString(key("recovery_question", account), question.trim());
        editor.apply();
    }

    public static synchronized void setPin(int account, String pin) {
        if (!isValidPin(pin)) {
            return;
        }
        Credential credential = createCredential(pin);
        SharedPreferences prefs = preferences();
        if (credential == null || prefs == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        storeCredential(editor, "pin", account, credential);
        editor.apply();
    }

    public static synchronized String getRecoveryQuestion(int account) {
        SharedPreferences prefs = preferences();
        return prefs == null ? null : prefs.getString(key("recovery_question", account), null);
    }

    public static synchronized boolean verifyRecoveryAnswer(int account, String answer) {
        if (answer == null) {
            return false;
        }
        String normalizedAnswer = normalizeAnswer(answer);
        return normalizedAnswer.length() > 0
                && verifyCredential(preferences(), "recovery", account, normalizedAnswer);
    }

    public static synchronized void setRecovery(int account, String question, String answer) {
        if (question == null || question.trim().length() == 0 || answer == null) {
            return;
        }
        String normalizedAnswer = normalizeAnswer(answer);
        if (normalizedAnswer.length() == 0) {
            return;
        }
        Credential credential = createCredential(normalizedAnswer);
        SharedPreferences prefs = preferences();
        if (credential == null || prefs == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        storeCredential(editor, "recovery", account, credential);
        editor.putString(key("recovery_question", account), question.trim());
        editor.apply();
    }

    private static String normalizeAnswer(String answer) {
        return answer.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isValidPin(String pin) {
        if (pin == null || pin.length() < 4 || pin.length() > 12) {
            return false;
        }
        for (int i = 0; i < pin.length(); i++) {
            if (!Character.isDigit(pin.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    public static synchronized boolean isBiometricEnabled(int account) {
        SharedPreferences prefs = preferences();
        return prefs != null && prefs.getBoolean(key("biometric_enabled", account), false);
    }

    public static synchronized void setBiometricEnabled(int account, boolean enabled) {
        SharedPreferences prefs = preferences();
        if (prefs != null) {
            prefs.edit().putBoolean(key("biometric_enabled", account), enabled).apply();
        }
    }
}
