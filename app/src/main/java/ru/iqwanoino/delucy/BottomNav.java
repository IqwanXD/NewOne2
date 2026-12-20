package ru.iqwanoino.delucy;

import android.content.Context;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Dock kaca mengambang dengan kolom pencarian dan dua tab utama. */
final class BottomNav extends LinearLayout {

    interface Listener {
        void onTab(int index);
    }

    static final int HOME = 0, PROFILE = 1;
    static final int COUNT = 2;

    private static final int[] ICONS = {R.drawable.ic_ios_home, R.drawable.ic_ios_person};
    private static final String[] LABELS = {"Beranda", "Profil"};

    private final ImageView[] icons = new ImageView[COUNT];
    private final FrameLayout[] pills = new FrameLayout[COUNT];
    private final TextView[] labels = new TextView[COUNT];
    private int selected = -1;

    BottomNav(Context c, final Listener l) {
        super(c);
        setOrientation(VERTICAL);
        setPadding(Ui.dp(8), Ui.dp(8), Ui.dp(8), Ui.dp(6));
        setBackground(Ui.rect(M3.alpha(Theme.SURFACE_HIGH, 0.94f), 30));
        setElevation(Ui.dp(8));

        LinearLayout items = new LinearLayout(c);
        items.setOrientation(HORIZONTAL);
        items.setGravity(Gravity.CENTER);
        for (int i = 0; i < COUNT; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(c);
            item.setOrientation(VERTICAL);
            item.setGravity(Gravity.CENTER);

            FrameLayout pill = new FrameLayout(c);
            ImageView ic = new ImageView(c);
            ic.setScaleType(ImageView.ScaleType.CENTER);
            pill.addView(ic, new FrameLayout.LayoutParams(Ui.dp(24), Ui.dp(24), Gravity.CENTER));
            item.addView(pill, Ui.lp(Ui.dp(56), Ui.dp(30)));

            TextView t = Ui.text(c, LABELS[i], 12, Theme.ON_VAR, false);
            t.setGravity(Gravity.CENTER);
            item.addView(t, Ui.lp(-2, -2, 0, Ui.dp(2), 0, 0));

            icons[i] = ic;
            pills[i] = pill;
            labels[i] = t;
            item.setOnClickListener(v -> {
                select(idx);
                if (l != null) l.onTab(idx);
            });
            items.addView(item, new LayoutParams(0, -2, 1f));
        }
        addView(items, new LayoutParams(-1, -2));
        select(HOME);
    }

    void setSearchBar(View searchBar) {
        searchBar.setBackground(Ui.rect(M3.alpha(Theme.SURFACE_HIGH, 0.88f), 26));
        addView(searchBar, 0, new LayoutParams(-1, Ui.dp(52)));
    }

    /** Sorot tab aktif tanpa memanggil listener. */
    void select(int idx) {
        selected = idx;
        for (int i = 0; i < COUNT; i++) {
            boolean on = i == idx;
            pills[i].setBackground(on ? Ui.rect(Theme.PRIM_CONT, 16) : null);
            icons[i].setImageDrawable(Ui.tinted(getContext(), ICONS[i], on ? Theme.PRIMARY : Theme.ON_VAR));
            labels[i].setTextColor(on ? Theme.PRIMARY : Theme.ON_VAR);
            labels[i].setTypeface(labels[i].getTypeface(), on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        }
    }

    int selected() {
        return selected;
    }
}
