package ru.iqwanoino.delucy;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import org.schabi.newpipe.extractor.ServiceList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Koordinator sumber musik online tanpa API key. Hasil tiap sumber langsung tampil begitu tiba.
 * Sumber yang gagal diam saja; pesan error hanya muncul bila tidak ada hasil sama sekali.
 * Setiap halaman di-cache terpisah (kunci: kata kunci + nomor halaman).
 */
final class Online {

    interface Source {
        int id();

        List<Library.Song> search(String q, int page) throws Exception;

        List<Library.Song> trending(int page) throws Exception;

        String resolve(Library.Song s) throws Exception;
    }

    /** Dipanggil di main thread. done = false berarti sumber lain masih berjalan. */
    interface Callback {
        void onUpdate(List<Library.Song> songs, String error, boolean done);
    }

    private static final String TAG = "Online";
    // Pencarian NewPipe di HP sering butuh 10 detik lebih (pemuatan base.js + beberapa permintaan),
    // jadi 9 detik membuang hasil YouTube yang sebenarnya sudah jadi. Hasil tetap tampil bertahap.
    private static final long GIVE_UP_MS = 20000;
    private static final ExecutorService POOL = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Source[] SOURCES = {
            // YouTube Music dan YouTube (InnerTube, NewPipe, Piped)
            new SrcNewPipe(Library.SRC_YTMUSIC, ServiceList.YouTube, true,
                    Collections.singletonList(NewPipeBackend.MUSIC_SONGS)),
            new SrcYouTube(),
            new SrcAudius()
    };

    private static Context app;

    private Online() { }

    static synchronized void init(Context c) {
        if (app == null) {
            app = c.getApplicationContext();
            Cache.init(app);
        }
    }

    static Context ctx() {
        return app;
    }

    /**
     * Ambil satu halaman hasil dari semua sumber. q kosong = populer.
     * fresh = true melewati cache (untuk tarik-untuk-muat).
     */
    static void fetch(Context c, final String q, final int page, final boolean fresh, final Callback cb) {
        init(c);
        final String term = q == null ? "" : q.trim();
        final boolean trending = term.isEmpty();
        final String key = (trending ? "#populer" : term.toLowerCase(Locale.ROOT)) + "#" + page;
        POOL.execute(() -> {
            if (!fresh) {
                List<Library.Song> hit = Cache.searchGet(key);
                if (hit != null && !hit.isEmpty()) {
                    List<Library.Song> allowed = new ArrayList<>();
                    for (Library.Song s : hit) {
                        if (isSupportedSource(s.source)) allowed.add(s);
                    }
                    if (!allowed.isEmpty()) {
                        MAIN.post(() -> cb.onUpdate(allowed, null, true));
                        return;
                    }
                }
            }
            if (!Net.online(app)) {
                MAIN.post(() -> cb.onUpdate(new ArrayList<Library.Song>(), "Tidak ada koneksi internet", true));
                return;
            }
            MAIN.post(() -> new Gather(cb, key, term, page).start(trending));
        });
    }

    /** Pengumpul hasil satu halaman. Semua state hanya disentuh dari main thread. */
    private static final class Gather {
        private final Callback cb;
        private final String key, term;
        private final int page;
        private final Map<Integer, List<Library.Song>> got = new HashMap<>();
        private int left;
        private boolean finished;
        private final Runnable giveUp = () -> finish(merge());

        Gather(Callback cb, String key, String term, int page) {
            this.cb = cb;
            this.key = key;
            this.term = term;
            this.page = page;
        }

        void start(final boolean trending) {
            left = SOURCES.length;
            MAIN.postDelayed(giveUp, GIVE_UP_MS);
            for (int i = 0; i < SOURCES.length; i++) {
                final int idx = i;
                final Source s = SOURCES[i];
                POOL.execute(() -> {
                    List<Library.Song> r = null;
                    try {
                        r = trending ? s.trending(page) : s.search(term, page);
                    } catch (Throwable e) {              // Error (mis. NoSuchMethodError) juga tidak boleh crash
                        android.util.Log.w(TAG, s.getClass().getSimpleName() + " gagal: " + e);
                    }
                    final List<Library.Song> fr = r;
                    MAIN.post(() -> part(idx, fr));
                });
            }
        }

        private void part(int idx, List<Library.Song> r) {
            if (finished) return;
            if (r != null && !r.isEmpty()) got.put(idx, r);
            left--;
            if (left <= 0) {
                finish(merge());
                return;
            }
            List<Library.Song> merged = merge();
            if (!merged.isEmpty()) cb.onUpdate(merged, null, false);
        }

        private void finish(List<Library.Song> merged) {
            if (finished) return;
            finished = true;
            MAIN.removeCallbacks(giveUp);
            String err = merged.isEmpty() ? "Tidak ada hasil dari internet" : null;
            cb.onUpdate(merged, err, true);
            if (!merged.isEmpty()) {
                final List<Library.Song> copy = new ArrayList<>(merged);
                POOL.execute(() -> Cache.searchPut(key, copy));
            }
        }

        /** Gabung bergantian antar sumber supaya semua sumber terlihat di bagian atas. */
        private List<Library.Song> merge() {
            List<Library.Song> out = new ArrayList<>();
            Set<Long> seen = new HashSet<>();
            int max = 0;
            for (List<Library.Song> p : got.values()) max = Math.max(max, p.size());
            for (int i = 0; i < max; i++) {
                for (int s = 0; s < SOURCES.length; s++) {
                    List<Library.Song> p = got.get(s);
                    if (p != null && i < p.size() && seen.add(p.get(i).id)) out.add(p.get(i));
                }
            }
            return out;
        }
    }

    /**
     * URL audio untuk diputar. Sinkron: panggil dari thread latar. Jika stream YouTube gagal,
     * lagu dengan judul yang sama dicari di sumber lain dan itu yang diputar.
     */
    /** Pool khusus pencarian padanan: semua sumber dicari bersamaan, dengan batas waktu total. */
    private static final java.util.concurrent.ExecutorService MATCH_POOL =
            java.util.concurrent.Executors.newFixedThreadPool(6);
    private static final long MATCH_MS = 9000;

    static String resolve(Library.Song s) throws Exception {
        try {
            return direct(s);
        } catch (Exception first) {
            if (s.source != Library.SRC_YOUTUBE && s.source != Library.SRC_YTMUSIC) throw first;
            java.util.concurrent.ExecutorCompletionService<String> cs =
                    new java.util.concurrent.ExecutorCompletionService<>(MATCH_POOL);
            int n = 0;
            for (Source src : SOURCES) {
                if (src.id() == s.source) continue;
                final Source fs = src;
                cs.submit(() -> {
                    for (Library.Song m : fs.search(s.title, 0)) {
                        if (sameSong(s, m)) return fs.resolve(m);
                    }
                    return null;
                });
                n++;
            }
            long deadline = System.currentTimeMillis() + MATCH_MS;
            for (int i = 0; i < n; i++) {
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) break;
                java.util.concurrent.Future<String> f = cs.poll(left, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (f == null) break;
                try {
                    String u = f.get();
                    if (u != null) return u;
                } catch (java.util.concurrent.ExecutionException ignored) { }
            }
            throw new java.io.IOException("YouTube tidak bisa diputar, dan tidak ada padanan di sumber lain");
        }
    }

    private static String direct(Library.Song s) throws Exception {
        for (Source src : SOURCES) {
            if (src.id() == s.source) return src.resolve(s);
        }
        throw new IllegalArgumentException("Sumber tidak dikenal");
    }

    /** Judul sama (abaikan huruf dan simbol) dan durasi tidak beda jauh. */
    private static boolean sameSong(Library.Song a, Library.Song b) {
        String x = norm(a.title), y = norm(b.title);
        if (x.isEmpty() || y.isEmpty()) return false;
        if (!(x.equals(y) || x.contains(y) || y.contains(x))) return false;
        return !(a.durationMs > 0 && b.durationMs > 0 && Math.abs(a.durationMs - b.durationMs) > 15000);
    }

    private static String norm(String t) {
        return t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    static String str(JSONObject o, String key) {
        if (o == null || o.isNull(key)) return "";
        return o.optString(key, "");
    }

    private static boolean isSupportedSource(int source) {
        return source == Library.SRC_YTMUSIC || source == Library.SRC_YOUTUBE
                || source == Library.SRC_AUDIUS;
    }
}
