package tw.nekomimi.nekogram.settings;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.TelegyouHiddenChats;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.TelegyouHiddenChatUi;

public class NekoHiddenChatsSettingsActivity extends BaseFragment {
    private TextSettingsCell pinCell;
    private TextSettingsCell recoveryCell;
    private TextCheckCell biometricCell;
    private TextInfoPrivacyCell countCell;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(LocaleController.getString(R.string.HiddenChats));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout frame = new FrameLayout(context);
        frame.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        frame.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        pinCell = new TextSettingsCell(context);
        pinCell.setOnClickListener(v -> TelegyouHiddenChatUi.showPasscodeSettings(this, UserConfig.selectedAccount, this::refresh));
        list.addView(pinCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        recoveryCell = new TextSettingsCell(context);
        recoveryCell.setOnClickListener(v -> TelegyouHiddenChatUi.showRecoverySettings(this, UserConfig.selectedAccount, this::refresh));
        list.addView(recoveryCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        biometricCell = new TextCheckCell(context, 23, true);
        biometricCell.setOnClickListener(this::onBiometricClick);
        list.addView(biometricCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        countCell = new TextInfoPrivacyCell(context);
        list.addView(countCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        TextInfoPrivacyCell noteCell = new TextInfoPrivacyCell(context);
        noteCell.setText(LocaleController.getString(R.string.HiddenChatsSettingsInfo));
        list.addView(noteCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        fragmentView = frame;
        refresh();
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void onBiometricClick(View view) {
        int account = UserConfig.selectedAccount;
        boolean enable = !TelegyouHiddenChats.isBiometricEnabled(account);
        if (!enable) {
            TelegyouHiddenChats.setBiometricEnabled(account, false);
            refresh();
            return;
        }
        if (!TelegyouHiddenChatUi.canUseBiometric(getParentActivity())) {
            new AlertDialog.Builder(getParentActivity())
                    .setTitle(LocaleController.getString(R.string.HiddenChatsBiometricUnavailableTitle))
                    .setMessage(LocaleController.getString(R.string.HiddenChatsBiometricUnavailable))
                    .setPositiveButton(LocaleController.getString(R.string.OK), null)
                    .show();
            refresh();
            return;
        }
        if (!TelegyouHiddenChats.isConfigured(account)) {
            TelegyouHiddenChatUi.showPasscodeSettings(this, account, () -> {
                TelegyouHiddenChats.setBiometricEnabled(account, true);
                refresh();
            });
            refresh();
            return;
        }
        TelegyouHiddenChats.setBiometricEnabled(account, true);
        refresh();
    }

    private void refresh() {
        if (pinCell == null) {
            return;
        }
        int account = UserConfig.selectedAccount;
        boolean configured = TelegyouHiddenChats.isConfigured(account);
        pinCell.setTextAndValue(LocaleController.getString(configured ? R.string.HiddenChatsChangePin : R.string.HiddenChatsSetupPin),
                configured ? LocaleController.getString(R.string.HiddenChatsConfigured) : LocaleController.getString(R.string.HiddenChatsNotConfigured), true);
        String question = TelegyouHiddenChats.getRecoveryQuestion(account);
        recoveryCell.setTextAndValue(LocaleController.getString(R.string.HiddenChatsRecoverySettings),
                question == null || question.trim().isEmpty() ? LocaleController.getString(R.string.HiddenChatsNotConfigured) : LocaleController.getString(R.string.HiddenChatsConfigured), true);
        biometricCell.setTextAndCheck(LocaleController.getString(R.string.HiddenChatsFingerprint),
                TelegyouHiddenChats.isBiometricEnabled(account), false);
        biometricCell.setEnabled(configured);
        countCell.setText(LocaleController.formatString("HiddenChatsCount", R.string.HiddenChatsCount,
                TelegyouHiddenChats.getHiddenCount(account)));
    }
}
