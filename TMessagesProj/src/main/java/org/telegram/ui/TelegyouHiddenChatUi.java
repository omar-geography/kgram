package org.telegram.ui;

import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.TelegyouHiddenChats;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Authentication and recovery UI for the local hidden-chat vault. */
public final class TelegyouHiddenChatUi {
    private static final Executor WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "HiddenChatsAuth");
        thread.setDaemon(true);
        return thread;
    });

    private TelegyouHiddenChatUi() {
    }

    public static boolean canUseBiometric(Context context) {
        if (context == null) {
            return false;
        }
        try {
            return BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                    == BiometricManager.BIOMETRIC_SUCCESS;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void showUnlock(BaseFragment fragment, int account, Runnable done) {
        if (!isUsable(fragment)) {
            return;
        }
        if (!TelegyouHiddenChats.isConfigured(account)) {
            showSetup(fragment, account, done);
        } else {
            showPin(fragment, account, done, false);
        }
    }

    public static void showPasscodeSettings(BaseFragment fragment, int account, Runnable done) {
        if (!isUsable(fragment)) {
            return;
        }
        if (!TelegyouHiddenChats.isConfigured(account)) {
            showSetup(fragment, account, done);
            return;
        }
        showPin(fragment, account, () -> showPinPair(fragment, pin -> background(() -> {
            TelegyouHiddenChats.setPin(account, pin);
            boolean saved = TelegyouHiddenChats.verifyPin(account, pin);
            onUi(() -> {
                if (saved) {
                    unlockThenDone(account, done);
                } else {
                    toast(fragment, R.string.HiddenChatsSaveFailed);
                }
            });
        })), true);
    }

    public static void showRecoverySettings(BaseFragment fragment, int account, Runnable done) {
        if (!isUsable(fragment)) {
            return;
        }
        if (!TelegyouHiddenChats.isConfigured(account)) {
            showSetup(fragment, account, done);
            return;
        }
        showPin(fragment, account, () -> showRecoveryFields(fragment, (question, answer) -> background(() -> {
            TelegyouHiddenChats.setRecovery(account, question, answer);
            boolean saved = question.equals(TelegyouHiddenChats.getRecoveryQuestion(account))
                    && TelegyouHiddenChats.verifyRecoveryAnswer(account, answer);
            onUi(() -> {
                if (saved) {
                    unlockThenDone(account, done);
                } else {
                    toast(fragment, R.string.HiddenChatsSaveFailed);
                }
            });
        })), true);
    }

    private static void showSetup(BaseFragment fragment, int account, Runnable done) {
        showPinPair(fragment, pin -> showRecoveryFields(fragment, (question, answer) -> background(() -> {
            TelegyouHiddenChats.configure(account, pin, question, answer);
            boolean saved = TelegyouHiddenChats.isConfigured(account)
                    && TelegyouHiddenChats.verifyPin(account, pin)
                    && TelegyouHiddenChats.verifyRecoveryAnswer(account, answer);
            onUi(() -> {
                if (saved) {
                    unlockThenDone(account, done);
                } else {
                    toast(fragment, R.string.HiddenChatsSaveFailed);
                }
            });
        })));
    }

    private static void showPin(BaseFragment fragment, int account, Runnable success, boolean settingsFlow) {
        Context context = fragment.getParentActivity();
        EditText pin = newPinEditText(context, R.string.HiddenChatsPin);
        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setTitle(getString(settingsFlow ? R.string.HiddenChatsVerifyTitle : R.string.HiddenChatsTitle))
                .setMessage(getString(settingsFlow ? R.string.HiddenChatsVerifyMessage : R.string.HiddenChatsEnterPin))
                .setView(fieldLayout(context, pin))
                .setPositiveButton(getString(R.string.HiddenChatsUnlock), (dialog, which) -> { });
        String recoveryQuestion = TelegyouHiddenChats.getRecoveryQuestion(account);
        if (!TextUtils.isEmpty(recoveryQuestion)) {
            builder.setNeutralButton(getString(R.string.HiddenChatsForgotPin), (dialog, which) -> showRecoveryUnlock(fragment, account, success));
        }
        if (TelegyouHiddenChats.isBiometricEnabled(account) && canUseBiometric(context)) {
            builder.setNegativeButton(getString(R.string.HiddenChatsFingerprint), (dialog, which) -> authenticateBiometric(fragment, account, success));
        }
        AlertDialog dialog = builder.create();
        dialog.show();
        dialog.getButton(-1).setOnClickListener(v -> {
            String value = value(pin);
            if (!TelegyouHiddenChats.isValidPin(value)) {
                toast(fragment, R.string.HiddenChatsInvalidPin);
                return;
            }
            dialog.dismiss();
            background(() -> {
                boolean valid = TelegyouHiddenChats.verifyPin(account, value);
                onUi(() -> {
                    if (valid) {
                        success.run();
                    } else {
                        toast(fragment, R.string.HiddenChatsWrongPin);
                        showPin(fragment, account, success, settingsFlow);
                    }
                });
            });
        });
    }

    private static void showPinPair(BaseFragment fragment, StringConsumer accepted) {
        Context context = fragment.getParentActivity();
        EditText first = newPinEditText(context, R.string.HiddenChatsPin);
        EditText second = newPinEditText(context, R.string.HiddenChatsConfirmPin);
        showForm(fragment, getString(R.string.HiddenChatsSetupTitle), getString(R.string.HiddenChatsSetupMessage),
                new EditText[]{first, second}, getString(R.string.HiddenChatsContinue), values -> {
                    if (!TelegyouHiddenChats.isValidPin(values[0])) {
                        toast(fragment, R.string.HiddenChatsInvalidPin);
                        return false;
                    }
                    if (!values[0].equals(values[1])) {
                        toast(fragment, R.string.HiddenChatsPinMismatch);
                        return false;
                    }
                    accepted.accept(values[0]);
                    return true;
                });
    }

    private static void showRecoveryFields(BaseFragment fragment, RecoveryConsumer accepted) {
        EditText question = newTextEditText(fragment.getParentActivity(), R.string.HiddenChatsRecoveryQuestion, false);
        EditText answer = newTextEditText(fragment.getParentActivity(), R.string.HiddenChatsRecoveryAnswer, true);
        showForm(fragment, getString(R.string.HiddenChatsRecoveryTitle), getString(R.string.HiddenChatsRecoveryMessage),
                new EditText[]{question, answer}, getString(R.string.HiddenChatsSave), values -> {
                    if (TextUtils.isEmpty(values[0]) || TextUtils.isEmpty(values[1])) {
                        toast(fragment, R.string.HiddenChatsRecoveryRequired);
                        return false;
                    }
                    accepted.accept(values[0], values[1]);
                    return true;
                });
    }

    private static void showRecoveryUnlock(BaseFragment fragment, int account, Runnable done) {
        String question = TelegyouHiddenChats.getRecoveryQuestion(account);
        if (TextUtils.isEmpty(question)) {
            toast(fragment, R.string.HiddenChatsRecoveryMissing);
            return;
        }
        EditText answer = newTextEditText(fragment.getParentActivity(), R.string.HiddenChatsRecoveryAnswer, true);
        showForm(fragment, getString(R.string.HiddenChatsRecoveryTitle), question, new EditText[]{answer}, getString(R.string.HiddenChatsContinue), values -> {
            background(() -> {
                boolean valid = TelegyouHiddenChats.verifyRecoveryAnswer(account, values[0]);
                onUi(() -> {
                    if (valid) {
                        showPinPair(fragment, newPin -> background(() -> {
                            TelegyouHiddenChats.setPin(account, newPin);
                            boolean saved = TelegyouHiddenChats.verifyPin(account, newPin);
                            onUi(() -> {
                                if (saved) {
                                    unlockThenDone(account, done);
                                } else {
                                    toast(fragment, R.string.HiddenChatsSaveFailed);
                                }
                            });
                        }));
                    } else {
                        toast(fragment, R.string.HiddenChatsWrongRecovery);
                    }
                });
            });
            return true;
        });
    }

    private static void authenticateBiometric(BaseFragment fragment, int account, Runnable done) {
        Context context = fragment.getParentActivity();
        if (!(context instanceof FragmentActivity) || !canUseBiometric(context)) {
            toast(fragment, R.string.HiddenChatsBiometricUnavailable);
            return;
        }
        try {
            Executor mainExecutor = ContextCompat.getMainExecutor(context);
            BiometricPrompt prompt = new BiometricPrompt((FragmentActivity) context, mainExecutor,
                    new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                            unlockThenDone(account, done);
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, CharSequence errString) {
                            if (errorCode != BiometricPrompt.ERROR_CANCELED && errorCode != BiometricPrompt.ERROR_USER_CANCELED) {
                                toast(fragment, R.string.HiddenChatsBiometricUnavailable);
                            }
                        }
                    });
            prompt.authenticate(new BiometricPrompt.PromptInfo.Builder()
                    .setTitle(getString(R.string.HiddenChatsTitle))
                    .setSubtitle(getString(R.string.HiddenChatsFingerprintPrompt))
                    .setNegativeButtonText(getString(R.string.Cancel))
                    .build());
        } catch (Throwable ignored) {
            toast(fragment, R.string.HiddenChatsBiometricUnavailable);
        }
    }

    private static void showForm(BaseFragment fragment, CharSequence title, CharSequence message, EditText[] fields,
                                 CharSequence positive, FormSubmit submit) {
        if (!isUsable(fragment)) {
            return;
        }
        AlertDialog dialog = new AlertDialog.Builder(fragment.getParentActivity())
                .setTitle(title)
                .setMessage(message)
                .setView(fieldLayout(fragment.getParentActivity(), fields))
                .setPositiveButton(positive, (d, which) -> { })
                .setNegativeButton(getString(R.string.Cancel), null)
                .create();
        dialog.show();
        dialog.getButton(-1).setOnClickListener(v -> {
            String[] values = new String[fields.length];
            for (int i = 0; i < fields.length; i++) {
                values[i] = value(fields[i]);
            }
            if (submit.submit(values)) {
                dialog.dismiss();
            }
        });
    }

    private static LinearLayout fieldLayout(Context context, EditText... fields) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        int horizontal = AndroidUtilities.dp(24);
        layout.setPadding(horizontal, AndroidUtilities.dp(4), horizontal, AndroidUtilities.dp(8));
        for (EditText field : fields) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = AndroidUtilities.dp(8);
            layout.addView(field, params);
        }
        return layout;
    }

    private static EditText newPinEditText(Context context, int hint) {
        EditText editText = new EditText(context);
        editText.setSingleLine(true);
        editText.setHint(getString(hint));
        editText.setTextSize(16);
        editText.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        return editText;
    }

    private static EditText newTextEditText(Context context, int hint, boolean secret) {
        EditText editText = new EditText(context);
        editText.setSingleLine(true);
        editText.setHint(getString(hint));
        editText.setTextSize(16);
        editText.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        return editText;
    }

    private static String value(EditText editText) {
        return editText == null || editText.getText() == null ? "" : editText.getText().toString().trim();
    }

    private static void unlockThenDone(int account, Runnable done) {
        background(() -> {
            TelegyouHiddenChats.unlock(account);
            onUi(() -> {
                if (done != null) {
                    done.run();
                }
            });
        });
    }

    private static boolean isUsable(BaseFragment fragment) {
        return fragment != null && fragment.getParentActivity() != null;
    }

    private static void toast(BaseFragment fragment, int message) {
        if (isUsable(fragment)) {
            Toast.makeText(fragment.getParentActivity(), getString(message), Toast.LENGTH_SHORT).show();
        }
    }

    private static String getString(int resource) {
        return org.telegram.messenger.LocaleController.getString(resource);
    }

    private static void background(Runnable action) {
        WORKER.execute(action);
    }

    private static void onUi(Runnable action) {
        AndroidUtilities.runOnUIThread(action);
    }

    private interface StringConsumer {
        void accept(String value);
    }

    private interface RecoveryConsumer {
        void accept(String question, String answer);
    }

    private interface FormSubmit {
        boolean submit(String[] values);
    }
}
