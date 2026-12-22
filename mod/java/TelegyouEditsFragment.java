package org.telegram.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.EditHistory;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.TelegyouLang;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

/** Telegyou: страница «История изменений» — список правок сообщений. */
public class TelegyouEditsFragment extends TelegyouPage {

    @Override
    protected String pageTitle() {
        return "Изменённые";
    }

    @Override
    public View createView(Context context) {
        View v = super.createView(context);
        TelegyouKit.dots((FrameLayout) v, new TelegyouUi.OnClick() {
            @Override
            public void run() {
                menu();
            }
        });
        return v;
    }

    private void menu() {
        try {
            org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
            b.setItems(new CharSequence[]{TelegyouLang.t("Удалить всё")}, (d, which) -> TelegyouKit.confirm(TelegyouEditsFragment.this,
                    "Удалить всю историю?", "Все сохранённые правки будут стёрты. Сами сообщения останутся.", "Удалить всё", new Runnable() {
                        @Override
                        public void run() {
                            EditHistory.clear();
                            rebuild();
                        }
                    }));
            showDialog(b.create());
        } catch (Throwable t) {
            org.telegram.messenger.FileLog.e(t);
        }
    }

    private String who(long dialogId) {
        try {
            if (dialogId > 0) {
                TLRPC.User u = MessagesController.getInstance(currentAccount).getUser(dialogId);
                if (u != null) {
                    return UserObject.getUserName(u);
                }
            } else {
                TLRPC.Chat chat = MessagesController.getInstance(currentAccount).getChat(-dialogId);
                if (chat != null) {
                    return chat.title;
                }
            }
        } catch (Throwable ignored) {
        }
        return TelegyouLang.t("Чат");
    }

    @Override
    protected void build(final Context c, LinearLayout list) {
        TelegyouKit.add(list, TelegyouUi.note(c, "Нажми на запись, чтобы увидеть, что менялось. Смахни влево, чтобы удалить; всё сразу — через три точки."), 0);
        org.telegram.messenger.EditHistory.Entries entries = EditHistory.all();
        if (entries == null || entries.items.isEmpty()) {
            TelegyouKit.add(list, TelegyouKit.empty(c, TelegyouUi.ARCHIVE, "Пока нет изменений", "Когда собеседник исправит сообщение, здесь появится история."), 16);
            return;
        }
        for (final org.telegram.messenger.EditHistory.Entry e : entries.items) {
            final LinearLayout row = TelegyouUi.card(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(TelegyouUi.dp(14), TelegyouUi.dp(14), TelegyouUi.dp(12), TelegyouUi.dp(14));
            String name = who(e.dialogId);
            row.addView(TelegyouKit.letter(c, name, e.dialogId), new LinearLayout.LayoutParams(TelegyouUi.dp(40), TelegyouUi.dp(40)));
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView n = TelegyouUi.text(c, "", 13.5f, 0x99FFFFFF, true);
            n.setText(name);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(n);
            TextView t = TelegyouUi.text(c, "", 15.5f, Color.WHITE, false);
            t.setText(e.name.length() == 0 ? TelegyouLang.t("(без текста)") : e.name);
            t.setMaxLines(3);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(0, TelegyouUi.dp(6), 0, 0);
            col.addView(t);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            cp.leftMargin = TelegyouUi.dp(12);
            row.addView(col, cp);
            row.addView(new TelegyouUi.Icon(c, TelegyouUi.CHEV, 0x80FFFFFF), new LinearLayout.LayoutParams(TelegyouUi.dp(22), TelegyouUi.dp(22)));
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    TelegyouUi.tick(v);
                    EditHistory.show(getParentActivity(), e.dialogId, e.msgId);
                }
            });
            TelegyouKit.swipe(row, new Runnable() {
                @Override
                public void run() {
                    EditHistory.remove(e.dialogId, e.msgId);
                    rebuild();
                }
            });
            TelegyouKit.add(list, row, 10);
        }
    }
}
