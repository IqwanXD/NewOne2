(() => {
  "use strict";

  const $ = (id) => document.getElementById(id);
  const native = window.Delucy;
  const views = ["discover", "library"];
  const state = {
    view: "discover",
    query: "",
    page: 0,
    done: false,
    loading: false,
    source: "all",
    library: "all",
    songs: [],
    liked: readStore("delucy-liked", []),
    playlists: readStore("delucy-playlists", []),
    playback: { playing: false, position: 0, duration: 0, shuffle: false, repeat: 0 },
    current: null,
    searchTimer: 0,
    toastTimer: 0,
    touchStart: null,
  };

  function readStore(key, fallback) {
    try {
      const value = JSON.parse(localStorage.getItem(key) || "null");
      return Array.isArray(value) ? value : fallback;
    } catch (_) {
      return fallback;
    }
  }

  function saveStore(key, value) {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch (_) {
      toast("Penyimpanan perangkat penuh");
    }
  }

  function text(node, value) {
    node.textContent = value == null ? "" : String(value);
  }

  function formatTime(ms) {
    const total = Math.max(0, Math.floor((Number(ms) || 0) / 1000));
    return `${Math.floor(total / 60)}:${String(total % 60).padStart(2, "0")}`;
  }

  function switchView(view) {
    if (!views.includes(view)) return;
    state.view = view;
    document.querySelectorAll(".view").forEach((el) => el.classList.toggle("active", el.id === view));
    document.querySelectorAll(".dock-button").forEach((el) => {
      const active = el.dataset.view === view;
      el.classList.toggle("active", active);
    });
    document.querySelector(".dock-indicator").style.transform =
      `translateX(${view === "library" ? "100%" : "0"})`;
    if (view === "library") renderLibrary();
  }

  function requestSongs(query = state.query, page = 0, fresh = false) {
    if (state.loading && page > 0) return;
    state.query = query.trim();
    state.loading = true;
    state.done = false;
    state.page = page;
    $("list-title").textContent = state.query ? "Hasil pencarian" : "Untukmu";
    $("list-eyebrow").textContent = state.query ? "HASIL MUSIK" : "PILIHAN HARI INI";
    $("load-more").hidden = true;
    if (page === 0) {
      state.songs = [];
      renderSongs();
    }
    if (native) native.search(state.query, page, fresh);
  }

  function onNativeResults(result) {
    const incoming = Array.isArray(result.items) ? result.items : [];
    if (result.page === 0) state.songs = incoming;
    else {
      const seen = new Set(state.songs.map((song) => song.id));
      incoming.forEach((song) => {
        if (!seen.has(song.id)) state.songs.push(song);
      });
    }
    state.loading = !result.done;
    state.done = Boolean(result.done);
    state.page = Number(result.page) || 0;
    $("load-more").hidden = state.done || state.songs.length === 0;
    renderSongs();
    if (result.done && state.songs.length === 0) {
      $("song-list").replaceChildren();
      empty($("song-list"), result.error || "Belum ada lagu yang cocok. Coba kata kunci lain.");
    }
  }

  function artElement(song, className) {
    const art = document.createElement("div");
    art.className = `${className} ${song && song.art ? "" : "art-placeholder"}`;
    if (song && song.art) {
      art.style.backgroundImage = `url("${song.art.replace(/["\\\n\r]/g, "")}")`;
      art.style.backgroundSize = "cover";
      art.style.backgroundPosition = "center";
    } else {
      const glyph = document.createElement("span");
      glyph.textContent = "♪";
      art.append(glyph);
    }
    return art;
  }

  function makeSongRow(song, options = {}) {
    const row = document.createElement("article");
    row.className = "song-row";
    row.dataset.songId = song.id;
    const art = artElement(song, "song-art");
    const meta = document.createElement("div");
    meta.className = "song-copy";
    const title = document.createElement("strong");
    title.textContent = song.title || "Tanpa judul";
    const detail = document.createElement("small");
    detail.textContent = [song.artist || "Artis tidak diketahui", song.source].filter(Boolean).join(" · ");
    meta.append(title, detail);

    const actions = document.createElement("div");
    actions.className = "row-actions";
    const like = document.createElement("button");
    like.className = `row-heart${state.liked.some((item) => item.id === song.id) ? " liked" : ""}`;
    like.type = "button";
    like.setAttribute("aria-label", "Sukai lagu");
    like.dataset.action = "like";
    like.textContent = state.liked.some((item) => item.id === song.id) ? "♥" : "♡";
    const play = document.createElement("button");
    play.className = "row-play";
    play.type = "button";
    play.setAttribute("aria-label", "Putar lagu");
    play.dataset.action = "play";
    play.textContent = "▶";
    actions.append(like, play);
    row.append(art, meta, actions);
    if (options.playlist) row.classList.add("playlist-song");
    return row;
  }

  function empty(parent, message) {
    const note = document.createElement("p");
    note.className = "empty-state";
    note.textContent = message;
    parent.append(note);
  }

  function renderSongs() {
    const list = $("song-list");
    list.replaceChildren();
    let songs = state.songs;
    if (state.source !== "all") {
      songs = songs.filter((song) => (song.source || "").toLowerCase().includes(state.source));
    }
    if (!songs.length) {
      empty(list, state.loading ? "Mencari musik…" : "Belum ada lagu untuk ditampilkan.");
      return;
    }
    songs.forEach((song) => list.append(makeSongRow(song)));
  }

  function renderLibrary() {
    const list = $("library-content");
    list.replaceChildren();
    text($("liked-count"), state.liked.length);
    if (state.library === "liked") {
      if (!state.liked.length) empty(list, "Lagu yang kamu sukai akan muncul di sini.");
      else state.liked.forEach((song) => list.append(makeSongRow(song)));
      return;
    }
    if (state.library === "playlists") {
      const create = document.createElement("button");
      create.className = "playlist-create";
      create.textContent = "+  Buat playlist";
      create.addEventListener("click", createPlaylist);
      list.append(create);
      if (!state.playlists.length) {
        empty(list, "Buat playlist pertamamu untuk merapikan lagu.");
        return;
      }
      state.playlists.forEach((playlist) => {
        const heading = document.createElement("button");
        heading.className = "song-row";
        const artwork = document.createElement("span");
        artwork.className = "song-art art-placeholder";
        const glyph = document.createElement("span");
        glyph.textContent = "♫";
        artwork.append(glyph);
        const meta = document.createElement("span");
        meta.className = "song-copy";
        const title = document.createElement("strong");
        title.textContent = playlist.name;
        const details = document.createElement("small");
        details.textContent = `${playlist.songs.length} lagu · ketuk untuk menambah lagu`;
        meta.append(title, details);
        const open = document.createElement("span");
        open.className = "row-play";
        open.textContent = "›";
        heading.append(artwork, meta, open);
        heading.addEventListener("click", () => addToPlaylist(playlist));
        list.append(heading);
        playlist.songs.forEach((song) => list.append(makeSongRow(song, { playlist: true })));
      });
      return;
    }
    if (!state.songs.length) {
      empty(list, "Cari musik di Jelajahi, lalu lagu-lagumu akan tampil di sini.");
      return;
    }
    state.songs.forEach((song) => list.append(makeSongRow(song)));
  }

  function createPlaylist() {
    const name = window.prompt("Nama playlist");
    if (!name || !name.trim()) return;
    state.playlists.push({ id: String(Date.now()), name: name.trim(), songs: [] });
    saveStore("delucy-playlists", state.playlists);
    renderLibrary();
    toast("Playlist dibuat");
  }

  function addToPlaylist(playlist) {
    const song = state.current || state.songs[0];
    if (!song) {
      toast("Putar atau cari lagu terlebih dahulu");
      return;
    }
    if (!playlist.songs.some((item) => item.id === song.id)) playlist.songs.push(song);
    saveStore("delucy-playlists", state.playlists);
    renderLibrary();
    toast(`Ditambahkan ke ${playlist.name}`);
  }

  function toggleLike(song) {
    if (!song) return;
    const index = state.liked.findIndex((item) => item.id === song.id);
    if (index >= 0) state.liked.splice(index, 1);
    else {
      state.liked.unshift(song);
      if (native) native.remember(song.id);
    }
    saveStore("delucy-liked", state.liked);
    updateLikeButtons();
    renderLibrary();
  }

  function findSong(id) {
    return [...state.songs, ...state.liked, ...state.playlists.flatMap((playlist) => playlist.songs)]
      .find((item) => item.id === id);
  }

  function updateLikeButtons() {
    const liked = state.current && state.liked.some((item) => item.id === state.current.id);
    $("player-like").textContent = liked ? "♥" : "♡";
    $("player-like").classList.toggle("liked", Boolean(liked));
    document.querySelectorAll(".song-row[data-song-id]").forEach((row) => {
      const on = state.liked.some((song) => song.id === row.dataset.songId);
      const button = row.querySelector(".row-heart");
      if (button) {
        button.textContent = on ? "♥" : "♡";
        button.classList.toggle("liked", on);
      }
    });
    text($("liked-count"), state.liked.length);
  }

  function openPlayer() {
    $("player-screen").classList.add("open");
    $("player-screen").setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";
  }

  function closePlayer() {
    $("player-screen").classList.remove("open");
    $("player-screen").setAttribute("aria-hidden", "true");
    document.body.style.overflow = "";
  }
  window.closePlayer = closePlayer;

  function onNativePlayback(playback) {
    state.playback = playback;
    const song = playback.song || null;
    if (song) {
      state.current = song;
      $("mini-player").hidden = false;
      $("feature-title").textContent = song.title;
      $("feature-artist").textContent = song.artist || "Artis tidak diketahui";
      $("mini-title").textContent = song.title;
      $("mini-artist").textContent = song.artist || "Artis tidak diketahui";
      $("player-title").textContent = song.title;
      $("player-artist").textContent = song.artist || "Artis tidak diketahui";
      $("source-label").textContent = song.source ? song.source.toUpperCase() : "DELUСY MUSIC";
      setArt($("feature-art"), song, "feature-art");
      setArt($("mini-art"), song, "mini-art");
      setArt($("player-art"), song, "album-art");
      updateLikeButtons();
    } else {
      $("mini-player").hidden = true;
    }
    const playing = Boolean(playback.playing);
    $("player-play").textContent = playing ? "Ⅱ" : "▶";
    $("mini-play").textContent = playing ? "Ⅱ" : "▶";
    $("feature-play").textContent = playing ? "Ⅱ" : "▶";
    $("player-play").setAttribute("aria-label", playing ? "Jeda" : "Putar");
    const duration = Number(playback.duration) || 0;
    const position = Math.min(Number(playback.position) || 0, duration || Infinity);
    const ratio = duration ? position / duration : 0;
    $("seek").value = String(Math.round(ratio * 1000));
    $("seek").style.setProperty("--progress", `${ratio * 100}%`);
    text($("elapsed"), formatTime(position));
    text($("remaining"), `-${formatTime(Math.max(0, duration - position))}`);
    $("mini-progress").style.width = `${ratio * 100}%`;
    $("shuffle").classList.toggle("active", Boolean(playback.shuffle));
    $("repeat").classList.toggle("active", Number(playback.repeat) !== 0);
    $("repeat").textContent = Number(playback.repeat) === 2 ? "↻¹" : "⟳";
  }

  function setArt(node, song, className) {
    node.className = `${className}${song && song.art ? "" : " art-placeholder"}`;
    node.style.backgroundImage = song && song.art ? `url("${song.art.replace(/["\\\n\r]/g, "")}")` : "";
    node.style.backgroundSize = "cover";
    node.style.backgroundPosition = "center";
    if (!song || !song.art) {
      node.replaceChildren();
      const mark = document.createElement("span");
      mark.textContent = "♪";
      node.append(mark);
    } else {
      node.replaceChildren();
    }
  }

  function onNativeQueue(queue) {
    if (!state.current && queue.current) state.current = queue.current;
  }

  function toast(message) {
    const node = $("toast");
    text(node, message);
    node.classList.add("show");
    clearTimeout(state.toastTimer);
    state.toastTimer = setTimeout(() => node.classList.remove("show"), 1900);
  }

  document.addEventListener("click", (event) => {
    const target = event.target.closest("button");
    if (!target) return;
    if (target.matches(".dock-button")) {
      switchView(target.dataset.view);
      return;
    }
    if (target.matches(".source-tab")) {
      document.querySelectorAll(".source-tab").forEach((tab) => tab.classList.toggle("selected", tab === target));
      state.source = target.dataset.source;
      renderSongs();
      return;
    }
    if (target.matches(".library-tab")) {
      document.querySelectorAll(".library-tab").forEach((tab) => tab.classList.toggle("selected", tab === target));
      state.library = target.dataset.library;
      renderLibrary();
      return;
    }
    const row = target.closest(".song-row[data-song-id]");
    if (row && target.dataset.action === "like") {
      const song = findSong(row.dataset.songId);
      toggleLike(song);
      return;
    }
    if (row && target.dataset.action === "play") {
      if (native) native.play(row.dataset.songId);
      openPlayer();
      return;
    }
    if (target.id === "refresh") {
      requestSongs(state.query, 0, true);
      return;
    }
    if (target.id === "load-more") {
      if (!state.done && !state.loading) requestSongs(state.query, state.page + 1, false);
      return;
    }
    if (target.id === "feature" || target.id === "mini-open") {
      openPlayer();
      return;
    }
    if (target.id === "feature-play") {
      if (state.current && native) native.toggle();
      else if (state.songs[0] && native) native.play(state.songs[0].id);
      return;
    }
    if (target.id === "mini-play" || target.id === "player-play") {
      if (native) native.toggle();
      return;
    }
    if (target.id === "mini-next" || target.id === "next") {
      if (native) native.next();
      return;
    }
    if (target.id === "previous") {
      if (native) native.previous();
      return;
    }
    if (target.id === "shuffle") {
      if (native) native.shuffle();
      return;
    }
    if (target.id === "repeat") {
      if (native) native.repeat();
      return;
    }
    if (target.id === "close-player") {
      closePlayer();
      return;
    }
    if (target.id === "player-like") {
      toggleLike(state.current);
      return;
    }
    if (target.id === "show-queue") {
      toast("Antrean mengikuti urutan pemutaran");
    }
  });

  $("search-input").addEventListener("input", (event) => {
    const value = event.target.value;
    $("clear-search").hidden = !value;
    clearTimeout(state.searchTimer);
    state.searchTimer = setTimeout(() => requestSongs(value), 350);
  });
  $("search-input").addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
      clearTimeout(state.searchTimer);
      requestSongs(event.currentTarget.value, 0, true);
      event.currentTarget.blur();
    }
  });
  $("clear-search").addEventListener("click", () => {
    $("search-input").value = "";
    $("clear-search").hidden = true;
    requestSongs("");
  });
  $("seek").addEventListener("input", (event) => {
    const ratio = Number(event.target.value) / 1000;
    event.target.style.setProperty("--progress", `${ratio * 100}%`);
  });
  $("seek").addEventListener("change", (event) => {
    if (native) native.seek(Math.round((Number(event.target.value) / 1000) * state.playback.duration));
  });
  $("feature").addEventListener("click", openPlayer);
  $("feature").addEventListener("keydown", (event) => {
    if (event.key === "Enter" || event.key === " ") openPlayer();
  });

  const dock = document.querySelector(".dock");
  const indicator = document.querySelector(".dock-indicator");
  let dockDrag = false;
  let dockMoved = false;
  let dockStartX = 0;
  dock.addEventListener("pointerdown", (event) => {
    dockDrag = true;
    dockMoved = false;
    dockStartX = event.clientX;
    indicator.classList.add("drag");
    dock.setPointerCapture(event.pointerId);
  });
  dock.addEventListener("pointermove", (event) => {
    if (!dockDrag) return;
    if (Math.abs(event.clientX - dockStartX) > 8) dockMoved = true;
    if (dockMoved) {
      const rect = dock.getBoundingClientRect();
      const progress = Math.max(0, Math.min(1, (event.clientX - rect.left) / rect.width));
      indicator.style.transform = `translateX(${progress > .5 ? "100%" : "0"})`;
    }
  });
  const endDockDrag = (event) => {
    if (!dockDrag) return;
    dockDrag = false;
    indicator.classList.remove("drag");
    if (dockMoved) {
      const rect = dock.getBoundingClientRect();
      switchView(event.clientX > rect.left + rect.width / 2 ? "library" : "discover");
    }
  };
  dock.addEventListener("pointerup", endDockDrag);
  dock.addEventListener("pointercancel", endDockDrag);
  dock.addEventListener("click", (event) => {
    if (dockMoved) {
      event.preventDefault();
      event.stopImmediatePropagation();
      dockMoved = false;
    }
  }, true);

  document.addEventListener("touchstart", (event) => {
    if (event.touches.length === 1) {
      state.touchStart = { x: event.touches[0].clientX, y: event.touches[0].clientY };
    }
  }, { passive: true });
  document.addEventListener("touchend", (event) => {
    if (!state.touchStart || !event.changedTouches.length) return;
    const dx = event.changedTouches[0].clientX - state.touchStart.x;
    const dy = event.changedTouches[0].clientY - state.touchStart.y;
    state.touchStart = null;
    if (Math.abs(dx) < 70 || Math.abs(dx) < Math.abs(dy) * 1.3) return;
    if ($("player-screen").classList.contains("open")) {
      if (native) dx < 0 ? native.next() : native.previous();
      return;
    }
    if (state.view === "discover") switchView(dx < 0 ? "library" : "discover");
    else switchView(dx < 0 ? "library" : "discover");
  }, { passive: true });

  window.onNativeResults = onNativeResults;
  window.onNativePlayback = onNativePlayback;
  window.onNativeQueue = onNativeQueue;
  window.onAndroidError = (message) => toast(message || "Terjadi kesalahan");
  window.onAndroidBack = () => {
    if ($("player-screen").classList.contains("open")) closePlayer();
    else if (native) native.exit();
  };

  text($("liked-count"), state.liked.length);
  renderLibrary();
  requestSongs("");
  setInterval(() => {
    if (native && state.playback.playing) native.state();
  }, 700);
})();
