package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.TelegyouLang;

/** Telegyou: кто печатал тебе. */
public class TelegyouTypingFragment extends TelegyouPage {

    @Override
    protected String pageTitle() {
        return "Кто печатает";
    }

    @Override
    public void onResume() {
        super.onResume();
        rebuild();
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        LinearLayout top = TelegyouUi.card(c);
        top.addView(new TelegyouUi.SwitchRow(c, TelegyouLang.t("Показывать, кто печатает"),
                TelegyouLang.t("Всплывающая подсказка, даже если ты в другом чате"),
                TelegyouTyping.enabled(), new TelegyouUi.OnBool() {
            @Override
            public void on(boolean v) {
                TelegyouTyping.setEnabled(v);
            }
        }));
        list.addView(top);
        TelegyouKit.add(list, TelegyouUi.note(c, "Видно только то, что человек печатает или записывает. Сам текст до отправки увидеть нельзя: Telegram его не передаёт."), 10);

        JSONArray log = TelegyouTyping.history();
        if (log.length() == 0) {
            TelegyouKit.add(list, TelegyouKit.empty(c, TelegyouUi.EYE, "Пока тихо", "Когда кто-то начнёт печатать тебе в личке, он появится здесь."), 18);
            return;
        }
        TelegyouKit.add(list, TelegyouUi.section(c, "Недавние"), 22);
        for (int i = 0; i < log.length(); i++) {
            final JSONObject o = log.optJSONObject(i);
            if (o == null) {
                continue;
            }
            LinearLayout row = TelegyouUi.card(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(13), TelegyouUi.dp(16), TelegyouUi.dp(13));
            row.addView(TelegyouKit.letter(c, o.optString("n"), o.optLong("id")), new LinearLayout.LayoutParams(TelegyouUi.dp(42), TelegyouUi.dp(42)));
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView n = TelegyouUi.text(c, o.optString("n"), 16, Color.WHITE, true);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(n);
            TextView s = TelegyouUi.text(c, TelegyouLang.t(o.optString("k")) + " · " + LocaleController.formatDateTime(o.optLong("d") / 1000, true), 13, 0x99FFFFFF, false);
            s.setPadding(0, TelegyouUi.dp(5), 0, 0);
            col.addView(s);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            cp.leftMargin = TelegyouUi.dp(12);
            row.addView(col, cp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (o.optInt("acc") != currentAccount) {
                        return;
                    }
                    Bundle args = new Bundle();
                    args.putLong("user_id", o.optLong("id"));
                    presentFragment(new ChatActivity(args));
                }
            });
            TelegyouUi.press(row);
            TelegyouKit.add(list, row, 8);
        }
        TelegyouKit.add(list, TelegyouKit.button(c, "Очистить список", true, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                TelegyouTyping.clear();
                rebuild();
            }
        }), 16);
    }
}
