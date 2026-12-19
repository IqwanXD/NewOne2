package ru.iqwanoino.delucy;

import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.StreamingService;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.AudioTrackType;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Semua layanan lewat NewPipeExtractor (library yang sama dengan aplikasi NewPipe). Hanya streaming:
 * URL audio diambil lalu langsung diputar, tanpa unduhan ke penyimpanan.
 *  - YouTube Music: YouTube dengan filter pencarian music_songs
 *  - YouTube: semua video
 *  - SoundCloud, Bandcamp: layanan NewPipe biasa (ref = URL item)
 * Siaran langsung dilewati karena tidak bisa diputar sebagai audio biasa.
 */
final class NewPipeBackend {

    /** Filter pencarian YouTube Music (WEB_REMIX), nama dari NewPipeExtractor. */
    static final String MUSIC_SONGS = "music_songs";

    private static boolean inited;

    private NewPipeBackend() { }

    private static synchronized void ensure() {
        if (!inited) {
            NewPipe.init(new NewPipeDownloader());
            inited = true;
        }
    }

    /** YouTube biasa (semua video). Dipakai SrcYouTube sebagai cadangan. */
    static List<Library.Song> search(String q) throws Exception {
        return search(ServiceList.YouTube, q, Collections.<String>emptyList(), true, Library.SRC_YOUTUBE);
    }

    /** Pencarian satu layanan. youtube = true berarti ref lagu adalah ID video, bukan URL. */
    static List<Library.Song> search(StreamingService svc, String q, List<String> filters,
                                     boolean youtube, int source) throws Exception {
        ensure();
        SearchInfo info = SearchInfo.getInfo(svc, svc.getSearchQHFactory().fromQuery(q, filters, ""));
        List<Library.Song> out = new ArrayList<>();
        for (InfoItem it : info.getRelatedItems()) {
            if (!(it instanceof StreamInfoItem)) continue;
            StreamInfoItem s = (StreamInfoItem) it;
            long dur = s.getDuration();
            if (dur <= 0) continue;                                   // siaran langsung
            String ref = youtube ? SrcYouTube.videoId(s.getUrl()) : (s.getUrl() == null ? "" : s.getUrl());
            if (ref.isEmpty()) continue;
            String art = "";
            int bestH = -2;
            if (s.getThumbnails() != null) {
                for (org.schabi.newpipe.extractor.Image im : s.getThumbnails()) {
                    if (im.getHeight() > bestH) {
                        bestH = im.getHeight();
                        art = im.getUrl();
                    }
                }
            }
            String artist = s.getUploaderName() == null ? "" : s.getUploaderName();
            if (artist.endsWith(" - Topic")) artist = artist.substring(0, artist.length() - 8);
            out.add(Library.Song.online(source, ref, s.getName(), artist, (int) (dur * 1000), art));
        }
        return out;
    }

    /** URL audio YouTube untuk ID video (dipakai SrcYouTube sebagai cadangan). */
    static String resolve(String videoId) throws Exception {
        return resolve(ServiceList.YouTube, videoId, true);
    }

    /**
     * URL audio progresif (HTTP biasa). Manifest DASH/HLS tidak bisa dibaca MediaPlayer, jadi dilewati.
     * Ekstraktor YouTube menyimpan kegagalan parsing pemutar (base.js) selama proses hidup, jadi
     * cache dibersihkan dan dicoba sekali lagi sebelum menyerah.
     */
    static String resolve(StreamingService svc, String ref, boolean youtube) throws Exception {
        ensure();
        String url = youtube ? "https://www.youtube.com/watch?v=" + ref : ref;
        try {
            return pick(svc, url);
        } catch (Exception first) {
            android.util.Log.w("NewPipeBackend", "resolve gagal, dicoba ulang: " + url + " -> " + first);
            if (youtube) YoutubeJavaScriptPlayerManager.clearAllCaches();
            return pick(svc, url);
        }
    }

    private static String pick(StreamingService svc, String url) throws Exception {
        StreamInfo info = StreamInfo.getInfo(svc, url);
        String best = null;
        int bestBr = -1;
        boolean bestM4a = false;
        for (AudioStream a : info.getAudioStreams()) {
            if (a.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) continue;
            // Lewati trek dubbing / deskripsi audio; pakai trek asli
            AudioTrackType tt = a.getAudioTrackType();
            if (tt != null && tt != AudioTrackType.ORIGINAL) continue;
            String u = a.getContent();
            if (u == null || u.isEmpty()) continue;
            boolean m4a = a.getFormat() == MediaFormat.M4A;
            int br = a.getAverageBitrate();
            if ((m4a && !bestM4a) || (m4a == bestM4a && br > bestBr)) {
                best = u;
                bestBr = br;
                bestM4a = m4a;
            }
        }
        if (best == null) throw new IOException("NewPipe: tidak ada stream audio progresif");
        return best;
    }
}
