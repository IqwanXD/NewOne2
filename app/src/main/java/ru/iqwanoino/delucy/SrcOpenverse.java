package ru.iqwanoino.delucy;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Openverse: mesin pencarian audio Creative Commons dan domain publik (openverse.org).
 * Tanpa API key untuk pemakaian biasa (dibatasi jumlah permintaan per menit).
 * Setiap hasil membawa URL file audio langsung dan durasi dalam milidetik, jadi lagu diputar utuh.
 */
final class SrcOpenverse implements Online.Source {

    private static final String API = "https://api.openverse.org/v1/audio/";
    private static final int PAGE = 25;

    @Override
    public int id() {
        return Library.SRC_OPENVERSE;
    }

    @Override
    public List<Library.Song> search(String q, int page) throws Exception {
        return query(q, page);
    }

    @Override
    public List<Library.Song> trending(int page) throws Exception {
        // Openverse tidak punya tangga lagu; kata umum dipakai sebagai tampilan awal
        return query("music", page);
    }

    @Override
    public String resolve(Library.Song s) {
        return s.ref;                       // ref sudah berupa URL file audio
    }

    private static List<Library.Song> query(String q, int page) throws Exception {
        String url = API + "?q=" + Net.enc(q) + "&page_size=" + PAGE + "&page=" + (page + 1);
        JSONObject r = new JSONObject(Net.get(url, 7000));
        JSONArray a = r.optJSONArray("results");
        List<Library.Song> out = new ArrayList<>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject t = a.optJSONObject(i);
            if (t == null) continue;
            String file = Online.str(t, "url");
            if (!file.startsWith("https://")) continue;
            int ms = t.optInt("duration", 0);
            if (ms <= 0) continue;                  // durasi tidak diketahui: dilewati
            out.add(Library.Song.online(Library.SRC_OPENVERSE, file, Online.str(t, "title"),
                    Online.str(t, "creator"), ms, Online.str(t, "thumbnail")));
        }
        return out;
    }
}
