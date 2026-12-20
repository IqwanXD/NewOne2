package ru.iqwanoino.delucy;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {

    private static final int REQUEST_NOTIFICATIONS = 31;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<Long, Library.Song> knownSongs = new HashMap<>();
    private final List<Library.Song> resultSongs = new ArrayList<>();
    private WebView web;
    private MusicService service;
    private boolean bound;
    private final AtomicInteger searchToken = new AtomicInteger();

    private final MusicService.Listener playerListener = () -> {
        pushPlayback();
        pushQueue();
    };

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((MusicService.LocalBinder) binder).get();
            service.addListener(playerListener);
            pushPlayback();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            if (service != null) service.removeListener(playerListener);
            service = null;
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Prefs.init(this);
        setupEdgeToEdge();

        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(13, 13, 17));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        WebView.setWebContentsDebuggingEnabled(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                }
                return !("file".equals(uri.getScheme())
                        && uri.getPath() != null
                        && uri.getPath().startsWith("/android_asset/"));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                pushPlayback();
                pushQueue();
            }
        });

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(true);
        web.addJavascriptInterface(new PlayerBridge(), "Delucy");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");

        try {
            startService(new Intent(this, MusicService.class));
        } catch (RuntimeException ignored) {
            android.util.Log.w("Delucy", "Tidak dapat memulai service playback; mencoba lewat binding", ignored);
        }
        bound = bindService(new Intent(this, MusicService.class), connection, Context.BIND_AUTO_CREATE);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
    }

    private void setupEdgeToEdge() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (Build.VERSION.SDK_INT >= 29) {
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            window.getDecorView().setSystemUiVisibility(
                    window.getDecorView().getSystemUiVisibility()
                            & ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            flags &= ~(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onPause() {
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (web != null) {
            web.evaluateJavascript("window.onAndroidBack && window.onAndroidBack()", null);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        searchToken.incrementAndGet();
        if (service != null) service.removeListener(playerListener);
        if (bound) unbindService(connection);
        if (web != null) {
            web.removeJavascriptInterface("Delucy");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    private void runJs(String expression) {
        if (web == null || isFinishing()) return;
        web.post(() -> {
            if (web != null) web.evaluateJavascript(expression, null);
        });
    }

    private void emit(String method, JSONObject payload) {
        runJs("window." + method + " && window." + method + "(" + payload.toString() + ")");
    }

    private static JSONObject songJson(Library.Song song) throws JSONException {
        JSONObject item = new JSONObject();
        item.put("id", Long.toString(song.id));
        item.put("title", song.title);
        item.put("artist", song.artist);
        item.put("album", song.album);
        item.put("duration", song.durationMs);
        item.put("art", song.artUrl);
        item.put("source", song.sourceName());
        return item;
    }

    private void pushPlayback() {
        if (service == null) return;
        JSONObject state = new JSONObject();
        try {
            Library.Song song = service.current();
            state.put("song", song == null ? JSONObject.NULL : songJson(song));
            state.put("playing", service.isPlaying());
            state.put("loading", service.isLoading());
            state.put("position", service.position());
            state.put("duration", service.duration());
            state.put("shuffle", service.isShuffle());
            state.put("repeat", service.getRepeat());
            state.put("hasPlayed", service.hasPlayed());
        } catch (JSONException ignored) {
            return;
        }
        emit("onNativePlayback", state);
    }

    private void pushQueue() {
        if (service == null) return;
        Library.Song current = service.current();
        if (current == null) return;
        JSONObject queue = new JSONObject();
        try {
            queue.put("current", songJson(current));
            Library.Song next = service.peekNext();
            queue.put("next", next == null ? JSONObject.NULL : songJson(next));
            Library.Song previous = service.peekPrev();
            queue.put("previous", previous == null ? JSONObject.NULL : songJson(previous));
        } catch (JSONException ignored) {
            return;
        }
        emit("onNativeQueue", queue);
    }

    private final class PlayerBridge {
        @JavascriptInterface
        public void search(String query, int page, boolean fresh) {
            final int token = searchToken.incrementAndGet();
            main.post(() -> Online.fetch(MainActivity.this, query, Math.max(0, page), fresh,
                    (songs, error, done) -> {
                        if (token != searchToken.get() || isFinishing()) return;
                        if (page == 0) resultSongs.clear();
                        if (songs != null) {
                            for (Library.Song song : songs) {
                                knownSongs.put(song.id, song);
                                boolean exists = false;
                                for (Library.Song current : resultSongs) {
                                    if (current.id == song.id) {
                                        exists = true;
                                        break;
                                    }
                                }
                                if (!exists) resultSongs.add(song);
                            }
                        }
                        JSONObject result = new JSONObject();
                        JSONArray items = new JSONArray();
                        try {
                            for (Library.Song song : songs == null
                                    ? new ArrayList<Library.Song>() : songs) items.put(songJson(song));
                            result.put("items", items);
                            result.put("query", query == null ? "" : query);
                            result.put("page", page);
                            result.put("done", done);
                            result.put("error", error == null ? JSONObject.NULL : error);
                        } catch (JSONException ignored) {
                            return;
                        }
                        emit("onNativeResults", result);
                    }));
        }

        @JavascriptInterface
        public void play(String songId) {
            main.post(() -> {
                if (service == null) return;
                long id;
                try {
                    id = Long.parseLong(songId);
                } catch (NumberFormatException e) {
                    return;
                }
                Library.Song song = knownSongs.get(id);
                if (song == null) song = Library.find(MainActivity.this, id);
                if (song == null) return;
                List<Library.Song> queue = new ArrayList<>(resultSongs);
                int position = queue.indexOf(song);
                if (position < 0) {
                    queue.clear();
                    queue.add(song);
                    position = 0;
                }
                service.playQueue(queue, position);
            });
        }

        @JavascriptInterface
        public void remember(String songId) {
            main.post(() -> {
                try {
                    Library.Song song = knownSongs.get(Long.parseLong(songId));
                    if (song != null) OnlineStore.put(MainActivity.this, song);
                } catch (NumberFormatException ignored) {
                    android.util.Log.w("Delucy", "ID lagu tidak valid untuk disimpan");
                }
            });
        }

        @JavascriptInterface public void toggle() { main.post(() -> { if (service != null) service.togglePlay(); }); }
        @JavascriptInterface public void next() { main.post(() -> { if (service != null) service.next(); }); }
        @JavascriptInterface public void previous() { main.post(() -> { if (service != null) service.prev(); }); }
        @JavascriptInterface public void shuffle() { main.post(() -> { if (service != null) service.toggleShuffle(); }); }
        @JavascriptInterface public void repeat() { main.post(() -> { if (service != null) service.cycleRepeat(); }); }

        @JavascriptInterface
        public void seek(int positionMs) {
            main.post(() -> {
                if (service != null) service.seekTo(Math.max(0, positionMs));
            });
        }

        @JavascriptInterface
        public void state() {
            main.post(MainActivity.this::pushPlayback);
        }

        @JavascriptInterface
        public void exit() {
            main.post(MainActivity.this::finish);
        }
    }
}
