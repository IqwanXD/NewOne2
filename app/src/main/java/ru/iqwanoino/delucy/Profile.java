package ru.iqwanoino.delucy;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Nama, bio, dan foto profil. Tersimpan di perangkat (SharedPreferences dan file internal). */
final class Profile {

    static final String DEF_NAME = "IqwanoINO";
    static final String DEF_BIO = "征服者的傳說 Ai";
    private static final String PREF = "profile";
    private static final String AVATAR = "avatar.jpg";

    private Profile() { }

    static String name(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("name", DEF_NAME);
    }

    static String bio(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("bio", DEF_BIO);
    }

    /** Foto profil, atau null bila belum pernah diganti. */
    static Bitmap avatarBitmap(Context c) {
        File f = new File(c.getFilesDir(), AVATAR);
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    static void save(Context c, String name, String bio, Bitmap avatar) throws IOException {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString("name", name)
                .putString("bio", bio)
                .apply();
        if (avatar != null) {
            File f = new File(c.getFilesDir(), AVATAR);
            try (FileOutputStream out = new FileOutputStream(f)) {
                if (!avatar.compress(Bitmap.CompressFormat.JPEG, 92, out)) {
                    throw new IOException("kompresi foto gagal");
                }
            }
        }
    }
}
