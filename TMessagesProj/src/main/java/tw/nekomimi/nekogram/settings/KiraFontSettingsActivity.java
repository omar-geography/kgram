package tw.nekomimi.nekogram.settings;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.R;
import org.telegram.messenger.kgram.KiraFonts;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Cells.TextCell;

import static org.telegram.messenger.LocaleController.getString;

public class KiraFontSettingsActivity extends BaseNekoSettingsActivity {
    private static final int PICK_TITLES = 17301, PICK_BODY = 17302;
    private int titlesRow, titlesPreview, bodyRow, bodyPreview;

    @Override
    protected String getActionBarTitle() { return getString(R.string.KiraFonts); }

    @Override
    protected void updateRows() {
        super.updateRows();
        titlesRow = addRow();
        titlesPreview = addRow();
        bodyRow = addRow();
        bodyPreview = addRow();
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == titlesRow || position == bodyRow) choose(position == titlesRow ? KiraFonts.TITLES : KiraFonts.BODY);
    }

    private void choose(String role) {
        Activity activity = getParentActivity();
        if (activity == null) return;
        CharSequence[] options = new CharSequence[KiraFonts.PRESET_NAMES.length + 2];
        options[0] = getString(R.string.KiraFontDefault);
        options[1] = getString(R.string.KiraFontChooseFile);
        for (int i = 0; i < KiraFonts.PRESET_NAMES.length; i++) options[i + 2] = KiraFonts.PRESET_NAMES[i];
        showDialog(new AlertDialog.Builder(activity)
                .setTitle(getString(KiraFonts.TITLES.equals(role) ? R.string.KiraFontTitles : R.string.KiraFontBody))
                .setItems(options, (dialog, which) -> {
                    if (which == 1) {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        // Some providers label TTF/OTF as application/octet-stream.
                        intent.setType("*/*");
                        try {
                            startActivityForResult(intent, KiraFonts.TITLES.equals(role) ? PICK_TITLES : PICK_BODY);
                        } catch (ActivityNotFoundException e) {
                            Toast.makeText(activity, getString(R.string.KiraFontInvalid), Toast.LENGTH_LONG).show();
                        }
                    } else KiraFonts.selectPreset(activity, role, which == 0 ? -1 : which - 2, this::refresh);
                }).setNegativeButton(getString(R.string.Cancel), null).create());
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if ((requestCode == PICK_TITLES || requestCode == PICK_BODY) && resultCode == Activity.RESULT_OK && data != null && data.getData() != null && getParentActivity() != null) {
            KiraFonts.importUri(getParentActivity(), requestCode == PICK_TITLES ? KiraFonts.TITLES : KiraFonts.BODY, data.getData(), this::refresh);
        }
    }

    @Override
    public void onResume() { super.onResume(); refresh(); }

    private void refresh() { if (listAdapter != null) listAdapter.notifyDataSetChanged(); }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new BaseListAdapter(context) {
            @Override
            public int getItemViewType(int position) { return TYPE_TEXT; }

            @Override
            public boolean isEnabled(RecyclerView.ViewHolder holder) {
                int position = holder.getAdapterPosition();
                return position == titlesRow || position == bodyRow;
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, boolean partial) {
                TextCell cell = (TextCell) holder.itemView;
                boolean title = position == titlesRow || position == titlesPreview;
                String role = title ? KiraFonts.TITLES : KiraFonts.BODY;
                if (position == titlesRow || position == bodyRow) {
                    cell.getTextView().setTypeface(org.telegram.messenger.AndroidUtilities.regular());
                    cell.setTextAndValue(getString(title ? R.string.KiraFontTitles : R.string.KiraFontBody), KiraFonts.selectedName(context, role), true);
                } else {
                    Typeface face = KiraFonts.selectedPreview(context, role);
                    cell.getTextView().setTypeface(face == null ? Typeface.DEFAULT : face);
                    cell.setText(getString(R.string.KiraFontSample), position == titlesPreview);
                    cell.getTextView().setText(getString(R.string.KiraFontSample), true);
                }
            }
        };
    }
}
