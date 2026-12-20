package ru.iqwanoino.delucy;

import android.app.Activity;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Tab Profil: header dengan gerigi (kanan atas), banner nama + bio + avatar yang bisa diketuk untuk
 * edit, lalu Recent (lagu terakhir diputar). Menu lain ditempatkan di bawah lewat addMenu.
 */
final class ProfilePage extends ScrollView {

    private static final int RECENT_MAX = 20;

    private final Activity act;
    private final HomePage.Player player;
    private final LinearLayout col;
    private final LinearLayout recentBox;
    private ImageView avatarView;
    private TextView nameView, bioView;

    ProfilePage(Activity a, HomePage.Player p, Runnable openSettings, Runnable openEdit) {
        super(a);
        act = a;
        player = p;
        setVerticalScrollBarEnabled(false);

        col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(20), 0, Ui.dp(20), 0);
        addView(col, new LayoutParams(-1, -2));

        LinearLayout header = new LinearLayout(a);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(Ui.title(a, "Profil", 30, Theme.ON), new LinearLayout.LayoutParams(0, -2, 1f));
        final ImageView more = Ui.iconButton(a, R.drawable.ic_ios_more, Theme.PRIMARY, 44, () -> { });
        more.setOnClickListener(v -> showMenu(v, openSettings, openEdit));
        header.addView(more, Ui.lp(Ui.dp(44), Ui.dp(44)));
        col.addView(header, Ui.lp(-1, -2, 0, Ui.dp(8), 0, Ui.dp(16)));

        col.addView(banner(openEdit), Ui.lp(-1, -2));

        recentBox = new LinearLayout(a);
        recentBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(recentBox, Ui.lp(-1, -2));

        reload();
    }

    /** Menu tambahan di bagian bawah halaman. */
    void addMenu(View v) {
        col.addView(v, Ui.lp(-1, -2));
    }

    /** Muat ulang nama, bio, foto, dan Recent. Dipanggil saat tab kembali tampil. */
    void reload() {
        nameView.setText(Profile.name(act));
        bioView.setText(Profile.bio(act));
        Bitmap bm = Profile.avatarBitmap(act);
        if (bm != null) avatarView.setImageBitmap(bm);
        else avatarView.setImageResource(R.drawable.avatar_profile);
        rebuildRecent();
    }

    /** Menu titik tiga: Edit profil dan Pengaturan. */
    private void showMenu(View anchor, final Runnable openSettings, final Runnable openEdit) {
        android.widget.PopupMenu pm = new android.widget.PopupMenu(act, anchor);
        pm.getMenu().add(0, 1, 0, "Edit profil");
        pm.getMenu().add(0, 2, 1, "Pengaturan");
        pm.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) openEdit.run();
            else openSettings.run();
            return true;
        });
        pm.show();
    }

    // ------------------------------------------------------------ banner

    private LinearLayout banner(Runnable openEdit) {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(18), Ui.dp(18), Ui.dp(18), Ui.dp(18));
        card.setBackground(Ui.ripple(Theme.SURFACE, 24));
        card.setClickable(true);
        card.setOnClickListener(v -> openEdit.run());

        avatarView = new ImageView(act);
        avatarView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Ui.round(avatarView, 36);
        card.addView(avatarView, Ui.lp(Ui.dp(72), Ui.dp(72)));

        LinearLayout texts = new LinearLayout(act);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Ui.dp(16);
        nameView = Ui.title(act, "", 22, Theme.ON);
        nameView.setSingleLine(true);
        texts.addView(nameView, Ui.lp(-1, -2));
        bioView = Ui.text(act, "", 14, Theme.ON_VAR, false);
        bioView.setMaxLines(2);
        texts.addView(bioView, Ui.lp(-1, -2, 0, Ui.dp(4), 0, 0));
        card.addView(texts, tl);
        return card;
    }

    // ------------------------------------------------------------ recent

    private void rebuildRecent() {
        recentBox.removeAllViews();
        recentBox.addView(Ui.title(act, "Recent", 20, Theme.ON), Ui.lp(-1, -2, 0, Ui.dp(28), 0, Ui.dp(12)));

        final List<Library.Song> recent = recentSongs(RECENT_MAX);
        if (recent.isEmpty()) {
            recentBox.addView(Ui.text(act, "Belum ada lagu yang diputar.", 15, Theme.ON_VAR, false),
                    Ui.lp(-1, -2));
            return;
        }
        for (int i = 0; i < recent.size(); i++) {
            recentBox.addView(recentRow(recent, i), Ui.lp(-1, -2, 0, 0, 0, Ui.dp(10)));
        }
    }

    private LinearLayout recentRow(final List<Library.Song> list, final int idx) {
        Library.Song s = list.get(idx);
        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        row.setBackground(Ui.rect(Theme.SURFACE, 16));

        ImageView art = new ImageView(act);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Ui.round(art, 10);
        Art.bind(art, s, Ui.tinted(act, R.drawable.ic_note, Theme.ON_VAR), Ui.dp(10));
        row.addView(art, Ui.lp(Ui.dp(52), Ui.dp(52)));

        LinearLayout texts = new LinearLayout(act);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = Ui.dp(12);
        TextView t = Ui.text(act, s.title, 15, Theme.ON, true);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(t, Ui.lp(-1, -2));
        TextView a = Ui.text(act, s.artist, 12, Theme.ON_VAR, false);
        a.setSingleLine(true);
        a.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(a, Ui.lp(-1, -2, 0, Ui.dp(2), 0, 0));
        row.addView(texts, tl);

        row.setOnClickListener(v -> player.play(list, idx));
        return row;
    }

    private List<Library.Song> recentSongs(int limit) {
        List<Library.Song> out = new ArrayList<>();
        for (long id : History.ids(act)) {
            Library.Song s = Library.find(act, id);
            if (s != null) out.add(s);
            if (out.size() >= limit) break;
        }
        return out;
    }
}
