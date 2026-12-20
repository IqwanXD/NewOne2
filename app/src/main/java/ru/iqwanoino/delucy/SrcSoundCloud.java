package ru.iqwanoino.delucy;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SoundCloud tanpa NewPipe. client_id diambil dari script halaman soundcloud.com (disimpan 6 jam),
 * lalu memakai API v2 publik. Stream dipilih progressive (MP3) dulu, HLS sebagai cadangan.
 * Link pendek (on.soundcloud.com) dibuka lebih dulu agar menjadi permalink, lalu di-resolve.
 */
final class SrcSoundCloud implements Online.Source {

    private static final String API = "https://api-v2.soundcloud.com/";
    private static final long CID_TTL = 6L * 3600_000L;
    private static final int PAGE = 25;
    private static final Pattern SCRIPT =
            Pattern.compile("src=\"(https://[a-z0-9.-]*sndcdn\\.com/assets/[^\"]+\\.js)\"");
    private static final Pattern CID = Pattern.compile("client_id\\s*[:=]\\s*\"([A-Za-z0-9]{32})\"");

    private static volatile String clientId;
    private static volatile long clientIdAt;

    @Override
    public int id() {
        return Library.SRC_SOUNDCLOUD;
    }

    @Override
    public List<Library.Song> search(String q, int page) throws Exception {
        String url = API + "search/tracks?q=" + Net.enc(q) + "&limit=" + PAGE
                + "&offset=" + (page * PAGE) + "&client_id=" + cid();
        JSONObject r = new JSONObject(Net.get(url, 7000));
        return tracks(r.optJSONArray("collection"));
    }

    @Override
    public List<Library.Song> trending(int page) throws Exception {
        List<Library.Song> out = new ArrayList<>();
        if (page > 0) return out;
        String url = API + "charts?kind=top&genre=soundcloud%3Agenres%3Aall-music&limit=" + PAGE
                + "&client_id=" + cid();
        JSONObject r = new JSONObject(Net.get(url, 7000));
        JSONArray a = r.optJSONArray("collection");
        if (a == null) return out;
        JSONArray tracks = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject item = a.optJSONObject(i);
            JSONObject t = item == null ? null : item.optJSONObject("track");
            if (t != null) tracks.put(t);
        }
        return tracks(tracks);
    }

    /** ref berisi id track. Stream diambil saat diputar, karena URL stream SoundCloud cepat kedaluwarsa. */
    @Override
    public String resolve(Library.Song s) throws Exception {
        JSONObject track = new JSONObject(Net.get(API + "tracks/" + Long.parseLong(s.ref)
                + "?client_id=" + cid(), 7000));
        return streamUrl(track);
    }

    /** Dari link pendek (on.soundcloud.com) atau permalink penuh ke lagu siap putar. */
    static Library.Song fromUrl(String link) throws Exception {
        String permalink = expand(link);
        JSONObject track = new JSONObject(Net.get(API + "resolve?url=" + Net.enc(permalink)
                + "&client_id=" + cid(), 7000));
        List<Library.Song> one = tracks(new JSONArray().put(track));
        if (one.isEmpty()) throw new IOException("Lagu SoundCloud tidak bisa dibaca");
        return one.get(0);
    }

    /** Mengikuti redirect link pendek dan mengembalikan URL akhirnya. */
    static String expand(String link) throws IOException {
        if (!link.contains("soundcloud.com")) throw new IOException("Bukan link SoundCloud");
        HttpURLConnection c = Net.open(link, 8000);
        try {
            c.setInstanceFollowRedirects(true);
            c.getResponseCode();
            return c.getURL().toString();
        } finally {
            c.disconnect();
        }
    }

    // ------------------------------------------------------------ client_id

    static String cid() throws IOException {
        String cached = clientId;
        if (cached != null && System.currentTimeMillis() - clientIdAt < CID_TTL) return cached;
        String home = Net.get("https://soundcloud.com", 8000);
        Matcher m = SCRIPT.matcher(home);
        List<String> scripts = new ArrayList<>();
        while (m.find()) scripts.add(m.group(1));
        // Bundle yang memuat client_id biasanya paling akhir
        for (int i = scripts.size() - 1; i >= 0 && i >= scripts.size() - 8; i--) {
            String js = Net.get(scripts.get(i), 8000);
            Matcher c = CID.matcher(js);
            if (c.find()) {
                clientId = c.group(1);
                clientIdAt = System.currentTimeMillis();
                return clientId;
            }
        }
        throw new IOException("client_id SoundCloud tidak ditemukan");
    }

    // ------------------------------------------------------------ parsing

    private static String streamUrl(JSONObject track) throws Exception {
        JSONObject media = track.optJSONObject("media");
        JSONArray tc = media == null ? null : media.optJSONArray("transcodings");
        if (tc == null || tc.length() == 0) throw new IOException("Tidak ada stream SoundCloud");

        JSONObject pick = null;
        for (int i = 0; i < tc.length(); i++) {
            JSONObject t = tc.optJSONObject(i);
            if (t == null) continue;
            String proto = t.optJSONObject("format") == null ? "" : t.optJSONObject("format").optString("protocol");
            if ("progressive".equals(proto)) { pick = t; break; }
            if (pick == null && "hls".equals(proto)) pick = t;
        }
        if (pick == null) pick = tc.optJSONObject(0);
        if (pick == null) throw new IOException("Stream SoundCloud tidak dikenal");

        String auth = track.optString("track_authorization", "");
        String url = pick.optString("url") + "?client_id=" + cid()
                + (auth.isEmpty() ? "" : "&track_authorization=" + Net.enc(auth));
        JSONObject r = new JSONObject(Net.get(url, 7000));
        String stream = r.optString("url", "");
        if (!stream.startsWith("https://")) throw new IOException("URL stream SoundCloud kosong");
        return stream;
    }

    private static List<Library.Song> tracks(JSONArray arr) {
        List<Library.Song> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject t = arr.optJSONObject(i);
            if (t == null || !t.optBoolean("streamable", true)) continue;
            long id = t.optLong("id", 0);
            String title = Online.str(t, "title");
            int ms = t.optInt("duration", 0);     // SoundCloud memakai milidetik
            if (id == 0 || title.isEmpty() || ms <= 0) continue;
            JSONObject user = t.optJSONObject("user");
            String artist = user == null ? "" : Online.str(user, "username");
            String art = Online.str(t, "artwork_url").replace("-large", "-t500x500");
            out.add(Library.Song.online(Library.SRC_SOUNDCLOUD, String.valueOf(id), title, artist, ms, art));
        }
        return out;
    }
}
