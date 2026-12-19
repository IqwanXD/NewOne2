package ru.iqwanoino.delucy;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Jamendo: musik independen berlisensi Creative Commons, lagu utuh (streaming MP3).
 * Butuh client_id gratis: daftar di devportal.jamendo.com lalu tempel di CLIENT_ID.
 * Selama CLIENT_ID kosong, sumber ini diam dan tidak mengganggu sumber lain.
 */
final class SrcJamendo implements Online.Source {

    static final String CLIENT_ID = "";

    private static final String API = "https://api.jamendo.com/v3.0/tracks/";
    private static final int PAGE = 25;

    @Override
    public int id() {
        return Library.SRC_JAMENDO;
    }

    @Override
    public List<Library.Song> search(String q, int page) throws Exception {
        if (CLIENT_ID.isEmpty()) return new ArrayList<>();
        return query("&search=" + Net.enc(q), page);
    }

    @Override
    public List<Library.Song> trending(int page) throws Exception {
        if (CLIENT_ID.isEmpty()) return new ArrayList<>();
        return query("&order=popularity_week", page);
    }

    @Override
    public String resolve(Library.Song s) {
        return s.ref;                       // ref sudah berupa URL stream MP3
    }

    private static List<Library.Song> query(String extra, int page) throws Exception {
        String url = API + "?client_id=" + Net.enc(CLIENT_ID) + "&format=json&audioformat=mp32"
                + "&limit=" + PAGE + "&offset=" + (page * PAGE) + extra;
        JSONObject r = new JSONObject(Net.get(url, 7000));
        JSONArray a = r.optJSONArray("results");
        List<Library.Song> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject t = a.optJSONObject(i);
            if (t == null) continue;
            String audio = Online.str(t, "audio");
            int sec = t.optInt("duration", 0);
            if (!audio.startsWith("https://") || sec <= 0) continue;
            out.add(Library.Song.online(Library.SRC_JAMENDO, audio, Online.str(t, "name"),
                    Online.str(t, "artist_name"), sec * 1000, Online.str(t, "album_image")));
        }
        return out;
    }
}
