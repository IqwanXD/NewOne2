package ru.iqwanoino.delucy;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;

/** Edit profil: foto, nama, dan bio. Disimpan di perangkat lewat Profile. */
public final class EditProfileActivity extends Activity {

    private static final int REQ_PICK = 41;
    private static final int AVATAR_PX = 512;

    private EditText nameIn, bioIn;
    private ImageView avatar;
    private Bitmap pending;          // foto baru yang belum disimpan

    @Override
    protected void onCreate(Bundle s) {
        super.onCreate(s);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.BG);
        root.setPadding(Ui.dp(20), Ui.dp(12), Ui.dp(20), Ui.dp(20));
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            Ui.readInsets(ins);
            root.setPadding(Ui.dp(20), Ui.insetTop + Ui.dp(12), Ui.dp(20), Ui.insetBottom + Ui.dp(20));
            return ins;
        });

        // Bar atas: kembali, judul, Simpan
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.iconButton(this, R.drawable.ic_back, Theme.PRIMARY, 44, this::finish),
                Ui.lp(Ui.dp(44), Ui.dp(44)));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
        tp.leftMargin = Ui.dp(8);
        top.addView(Ui.title(this, "Edit profil", 22, Theme.ON), tp);
        TextView save = Ui.text(this, "Simpan", 16, Theme.PRIMARY, true);
        save.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        save.setOnClickListener(v -> onSave());
        top.addView(save, Ui.lp(-2, -2));
        root.addView(top, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(12)));

        // Foto dengan tombol pensil di pojok kanan bawah
        FrameLayout wrap = new FrameLayout(this);
        avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Ui.round(avatar, 60);
        loadAvatar();
        wrap.addView(avatar, new FrameLayout.LayoutParams(Ui.dp(120), Ui.dp(120)));

        ImageView pencil = new ImageView(this);
        pencil.setBackground(Ui.rect(Theme.PRIMARY, 22));
        pencil.setImageDrawable(Ui.tinted(this, R.drawable.ic_pencil, Theme.BG));
        pencil.setPadding(Ui.dp(9), Ui.dp(9), Ui.dp(9), Ui.dp(9));
        pencil.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            startActivityForResult(i, REQ_PICK);
        });
        wrap.addView(pencil, new FrameLayout.LayoutParams(Ui.dp(40), Ui.dp(40), Gravity.END | Gravity.BOTTOM));

        LinearLayout.LayoutParams wl = Ui.lp(Ui.dp(120), Ui.dp(120), 0, Ui.dp(16), 0, Ui.dp(24));
        wl.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(wrap, wl);

        nameIn = field(root, "Pengguna", Profile.name(this), false);
        bioIn = field(root, "Tentang", Profile.bio(this), true);

        TextView note = Ui.text(this, "Foto, nama, dan bio hanya disimpan di perangkat ini.",
                13, Theme.ON_VAR, false);
        note.setPadding(Ui.dp(16), Ui.dp(4), 0, 0);
        root.addView(note, Ui.lp(-1, -2));

        setContentView(root);
    }

    private EditText field(LinearLayout root, String label, String value, boolean multi) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(Ui.dp(16));
        g.setStroke(Ui.dp(1), Theme.ON_VAR);
        g.setColor(0x00000000);
        box.setBackground(g);

        box.addView(Ui.text(this, label, 12, Theme.ON_VAR, false));

        EditText e = new EditText(this);
        e.setBackground(null);
        e.setPadding(0, Ui.dp(4), 0, 0);
        e.setText(value);
        e.setTextColor(Theme.ON);
        e.setHintTextColor(Theme.ON_VAR);
        e.setTextSize(16);
        e.setTypeface(Fonts.regular(this));
        if (multi) {
            e.setMinLines(3);
            e.setGravity(Gravity.TOP | Gravity.START);
        } else {
            e.setSingleLine(true);
        }
        box.addView(e, Ui.lp(-1, -2));

        root.addView(box, Ui.lp(-1, -2, 0, 0, 0, Ui.dp(16)));
        return e;
    }

    private void loadAvatar() {
        Bitmap bm = Profile.avatarBitmap(this);
        if (bm != null) avatar.setImageBitmap(bm);
        else avatar.setImageResource(R.drawable.avatar_profile);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        Bitmap bm = decodeSquare(data.getData());
        if (bm == null) {
            Toast.makeText(this, "Foto tidak bisa dibuka", Toast.LENGTH_SHORT).show();
            return;
        }
        pending = bm;
        avatar.setImageBitmap(bm);
    }

    /** Potong jadi persegi di tengah lalu perkecil ke AVATAR_PX. */
    private Bitmap decodeSquare(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            Bitmap src = BitmapFactory.decodeStream(in, null, o);
            if (src == null) return null;
            int side = Math.min(src.getWidth(), src.getHeight());
            Bitmap sq = Bitmap.createBitmap(src, (src.getWidth() - side) / 2,
                    (src.getHeight() - side) / 2, side, side);
            return Bitmap.createScaledBitmap(sq, AVATAR_PX, AVATAR_PX, true);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private void onSave() {
        String n = nameIn.getText().toString().trim();
        if (n.isEmpty()) {
            Toast.makeText(this, "Nama tidak boleh kosong", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            Profile.save(this, n, bioIn.getText().toString().trim(), pending);
        } catch (IOException e) {
            Toast.makeText(this, "Foto gagal disimpan", Toast.LENGTH_SHORT).show();
            return;
        }
        finish();
    }
}
