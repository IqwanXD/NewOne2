package ru.iqwanoino.delucy;

import org.schabi.newpipe.extractor.StreamingService;

import java.util.ArrayList;
import java.util.List;

/**
 * Sumber online yang seluruhnya lewat NewPipeExtractor (YouTube Music, YouTube, SoundCloud, Bandcamp).
 * Hanya streaming. Halaman berikutnya belum dipakai, jadi page > 0 selalu kosong.
 */
final class SrcNewPipe implements Online.Source {

    private final int id;
    private final StreamingService svc;
    private final boolean youtube;
    private final List<String> filters;

    SrcNewPipe(int id, StreamingService svc, boolean youtube, List<String> filters) {
        this.id = id;
        this.svc = svc;
        this.youtube = youtube;
        this.filters = filters;
    }

    @Override
    public int id() {
        return id;
    }

    @Override
    public List<Library.Song> search(String q, int page) throws Exception {
        if (page > 0) return new ArrayList<>();
        return NewPipeBackend.search(svc, q, filters, youtube, id);
    }

    /** Tampilan awal: tangga lagu YouTube Music (hanya sumber YouTube Music). */
    @Override
    public List<Library.Song> trending(int page) {
        if (youtube) {
            try {
                return YtInnerTube.trending(page);
            } catch (Exception e) {
                android.util.Log.w("SrcNewPipe", "trending YouTube Music gagal: " + e);
            }
        }
        return new ArrayList<>();
    }

    @Override
    public String resolve(Library.Song s) throws Exception {
        // YouTube dan YouTube Music memakai jalur YouTube lengkap (InnerTube, NewPipe, Piped)
        if (youtube) return new SrcYouTube().resolve(s);
        return NewPipeBackend.resolve(svc, s.ref, false);
    }
}
