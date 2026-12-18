package com.retrotech.tube;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.Page;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.channel.ChannelInfo;
import org.schabi.newpipe.extractor.channel.ChannelInfoItem;
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo;
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs;
import org.schabi.newpipe.extractor.comments.CommentsInfo;
import org.schabi.newpipe.extractor.comments.CommentsInfoItem;
import org.schabi.newpipe.extractor.playlist.PlaylistInfo;
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.stream.SubtitlesStream;
import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler;
import org.schabi.newpipe.extractor.linkhandler.SearchQueryHandler;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper;
import org.schabi.newpipe.extractor.services.youtube.YoutubeService;
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.DeliveryMethod;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.extractor.stream.VideoStream;

/**
 * YouTube для «Груши.Видео»: поиск, подсказки, страница видео (с прямыми ссылками на потоки), каналы.
 * Всё через NewPipe Extractor; все вызовы — в фоновых потоках, наружу отдаются CompletableFuture.
 * Не зависит от Minecraft (проверяется отдельно, smoke-тестом на CI).
 */
public final class Tube {
    /** Заполняется в init() (в фоновом потоке): ServiceList поднимает все сервисы NewPipe, это заметная пауза. */
    private static volatile YoutubeService YT;
    private static final Localization LOC = new Localization("ru", "RU");
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "PearTube-net");
        t.setDaemon(true);
        return t;
    });
    private static volatile boolean ready;

    /** Видео в списке. shorts — вертикальный ролик. */
    public record Vid(String id, String url, String title, String channel, String channelUrl, long seconds, long views,
                      String ago, String thumb, boolean live, String avatar, boolean shorts) {}

    /** Плейлист в списке. */
    public record Plist(String url, String name, String channel, String thumb, long count) {}

    /** Страница плейлиста. */
    public record PlaylistPage(String url, String name, String channel, long count, List<Vid> vids, Object more) {}

    /** Комментарий; repliesPage — как подгрузить ответы (или null). */
    public record Comment(String author, String avatar, String authorUrl, String text, int likes, String ago, int replies,
                          Object repliesPage, boolean pinned, boolean hearted, boolean owner) {}

    public record Comments(List<Comment> items, Object more, int count, boolean disabled) {}

    /** Дорожка субтитров (WebVTT). */
    public record Caption(String lang, String name, boolean auto, String url) {}

    /** Одна реплика субтитров. */
    public record Cue(long startMs, long endMs, String text) {}

    /** Вкладка канала: видео, shorts, трансляции, плейлисты. */
    public record Tab(String kind, Object handler) {}

    public record TabPage(List<Vid> vids, List<Plist> lists, Object more) {}

    /** Канал в списке (из поиска). */
    public record Chan(String url, String name, String avatar, long subs, long videos) {}

    /** Страница ленты: элементы и то, как подгрузить следующую. */
    public record Feed(List<Vid> vids, List<Chan> chans, List<Plist> lists, Object more, String suggestion) {}

    /** Выбранные для показа потоки. */
    /** quality — «высота» для меню качества (у вертикальных — короткая сторона). */
    public record Source(String videoUrl, long videoLength, int width, int height, int fps, String codec,
                         String audioUrl, long audioLength, String userAgent, String hlsUrl, List<Integer> heights, int quality) {}

    /** Страница видео. */
    /** Песня для «Музыки»: только звук и похожие треки (для «радио» после конца очереди). */
    public record Audio(Source source, long seconds, List<Vid> related) {}

    public record Video(Vid vid, String description, long likes, long subs, Source source, List<Vid> related, List<Caption> captions) {}

    /** Страница канала. */
    public record Channel(String url, String name, String avatar, String banner, long subs, String description,
                          List<Vid> vids, Object more, List<Tab> tabs) {}

    private Tube() {}

    public static synchronized void init() {
        if (ready) return;
        NewPipe.init(new TubeHttp(), LOC, new ContentCountry("RU"));
        YT = ServiceList.YouTube;
        ready = true;
    }

    public static boolean ready() {
        return ready;
    }

    // ------------------------------------------------------------------ кэш страниц видео
    /** Страница видео живёт ~6 ч (ссылки на потоки подписаны), берём с запасом 2 ч. */
    private static final long INFO_TTL_MS = 2 * 3600_000L;
    private static final int INFO_MAX = 24;
    private record Cached(CompletableFuture<StreamInfo> info, long at) {}
    private static final Map<String, Cached> INFOS = new LinkedHashMap<>(32, 0.75F, true);

    /** Страница видео из кэша или из сети (одна загрузка на видео, даже если просят сразу несколько раз). */
    private static CompletableFuture<StreamInfo> info(String url, boolean fresh) {
        String id = videoId(url);
        String key = id != null ? id : url;
        synchronized (INFOS) {
            Cached c = INFOS.get(key);
            long now = System.currentTimeMillis();
            boolean stale = c == null || now - c.at() > INFO_TTL_MS || c.info().isCompletedExceptionally()
                    || fresh && c.info().isDone();
            if (!stale) return c.info();
            CompletableFuture<StreamInfo> f = async(() -> StreamInfo.getInfo(YT, url));
            INFOS.put(key, new Cached(f, now));
            while (INFOS.size() > INFO_MAX) {
                var it = INFOS.entrySet().iterator();
                it.next();
                it.remove();
            }
            return f;
        }
    }

    /** Заранее загрузить страницу видео (наведение на превью): клик потом открывает видео почти сразу. */
    public static void prefetch(String url) {
        if (url == null || videoId(url) == null) return;
        synchronized (INFOS) {
            String id = videoId(url);
            Cached c = INFOS.get(id);
            if (c != null && System.currentTimeMillis() - c.at() < INFO_TTL_MS && !c.info().isCompletedExceptionally()) return;
            long busy = INFOS.values().stream().filter(x -> !x.info().isDone()).count();
            if (busy >= 2) return;                // не забиваем сеть: не больше двух предзагрузок сразу
        }
        info(url, false);
    }

    /** Есть ли готовая страница видео (для отладки и подсказок). */
    public static boolean cached(String url) {
        String id = videoId(url);
        if (id == null) return false;
        synchronized (INFOS) {
            Cached c = INFOS.get(id);
            return c != null && c.info().isDone() && !c.info().isCompletedExceptionally();
        }
    }

    private static <T> CompletableFuture<T> async(Call<T> c) {
        return CompletableFuture.supplyAsync(() -> {
            init();
            try {
                return c.call();
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, POOL);
    }

    private interface Call<T> {
        T call() throws Exception;
    }

    // ------------------------------------------------------------------ поиск и лента
    /** Поиск видео (и каналов, если withChannels). more — продолжение из прошлого ответа или null. */
    public static CompletableFuture<Feed> search(String query, boolean withChannels, Object more) {
        return search(query, withChannels, more, false);
    }

    /** onlyShorts — оставить только вертикальные ролики (лента Shorts). */
    public static CompletableFuture<Feed> search(String query, boolean withChannels, Object more, boolean onlyShorts) {
        return async(() -> {
            List<String> filter = List.of(withChannels ? YoutubeSearchQueryHandlerFactory.ALL : YoutubeSearchQueryHandlerFactory.VIDEOS);
            SearchQueryHandler q = YT.getSearchQHFactory().fromQuery(query, filter, "");
            List<InfoItem> items;
            Page next;
            String suggestion = null;
            if (more instanceof Page page) {
                ListExtractor.InfoItemsPage<InfoItem> p = SearchInfo.getMoreItems(YT, q, page);
                items = p.getItems();
                next = p.getNextPage();
            } else {
                SearchInfo info = SearchInfo.getInfo(YT, q);
                items = info.getRelatedItems();
                next = info.getNextPage();
                suggestion = info.getSearchSuggestion();
            }
            List<Vid> vids = new ArrayList<>();
            List<Chan> chans = new ArrayList<>();
            List<Plist> lists = new ArrayList<>();
            for (InfoItem it : items) {
                if (it instanceof StreamInfoItem s) {
                    Vid v = vid(s);
                    if (v != null && (!onlyShorts || v.shorts() || (v.seconds() > 0 && v.seconds() <= 75))) vids.add(v);
                } else if (withChannels && it instanceof ChannelInfoItem c) {
                    chans.add(new Chan(c.getUrl(), c.getName(), best(c.getThumbnails(), 88), c.getSubscriberCount(), c.getStreamCount()));
                } else if (withChannels && it instanceof PlaylistInfoItem p) {
                    lists.add(plist(p));
                }
            }
            return new Feed(vids, chans, lists, Page.isValid(next) ? next : null, suggestion);
        });
    }

    // ------------------------------------------------------------------ музыка
    /**
     * Поиск песен в YouTube Music (квадратные обложки, исполнитель вместо канала). Если раздел музыки не
     * ответил — обычный поиск, только ролики длиной с песню.
     */
    public static CompletableFuture<Feed> music(String query, Object more) {
        return async(() -> {
            if (!(more instanceof Fallback)) {
                try {
                    return musicSearch(query, more);
                } catch (Exception e) {
                    if (more != null) throw e;
                }
            }
            Object page = more instanceof Fallback f ? f.page : null;
            List<String> filter = List.of(YoutubeSearchQueryHandlerFactory.VIDEOS);
            SearchQueryHandler q = YT.getSearchQHFactory().fromQuery(query, filter, "");
            List<InfoItem> items;
            Page next;
            if (page instanceof Page p) {
                ListExtractor.InfoItemsPage<InfoItem> r = SearchInfo.getMoreItems(YT, q, p);
                items = r.getItems();
                next = r.getNextPage();
            } else {
                SearchInfo info = SearchInfo.getInfo(YT, q);
                items = info.getRelatedItems();
                next = info.getNextPage();
            }
            List<Vid> vids = new ArrayList<>();
            for (InfoItem it : items) {
                if (it instanceof StreamInfoItem s) {
                    Vid v = vid(s);
                    if (v != null && !v.live() && !v.shorts() && v.seconds() >= 50 && v.seconds() <= 900) vids.add(v);
                }
            }
            return new Feed(vids, List.of(), List.of(), Page.isValid(next) ? new Fallback(next) : null, null);
        });
    }

    private record Fallback(Page page) {}

    private static Feed musicSearch(String query, Object more) throws Exception {
        List<String> filter = List.of(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS);
        SearchQueryHandler q = YT.getSearchQHFactory().fromQuery(query, filter, "");
        List<InfoItem> items;
        Page next;
        if (more instanceof Page page) {
            ListExtractor.InfoItemsPage<InfoItem> p = SearchInfo.getMoreItems(YT, q, page);
            items = p.getItems();
            next = p.getNextPage();
        } else {
            SearchInfo info = SearchInfo.getInfo(YT, q);
            items = info.getRelatedItems();
            next = info.getNextPage();
        }
        List<Vid> vids = new ArrayList<>();
        for (InfoItem it : items) {
            if (!(it instanceof StreamInfoItem s)) continue;
            String id = videoId(s.getUrl());
            if (id == null) continue;
            String art = squareArt(best(s.getThumbnails(), 226));
            vids.add(new Vid(id, "https://www.youtube.com/watch?v=" + id, s.getName(), artist(s.getUploaderName()), s.getUploaderUrl(),
                    s.getDuration(), s.getViewCount(), null, art != null ? art : "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg",
                    false, null, false));
        }
        if (vids.isEmpty() && more == null) throw new IOException("no music results");
        return new Feed(vids, List.of(), List.of(), Page.isValid(next) ? next : null, null);
    }

    /** «Artist - Topic» (автоканалы YouTube) → «Artist». */
    public static String artist(String name) {
        if (name == null) return null;
        return name.endsWith(" - Topic") ? name.substring(0, name.length() - 8) : name;
    }

    /** Обложки YouTube Music (lh3.googleusercontent): просим квадрат 226 px в JPEG (webp не декодируется). */
    private static String squareArt(String url) {
        if (url == null) return null;
        if (url.contains("googleusercontent.com") || url.contains("ggpht.com")) {
            int eq = url.lastIndexOf('=');
            if (eq > url.lastIndexOf('/')) url = url.substring(0, eq);
            return url + "=w226-h226-l90-rj";
        }
        return url.contains(".webp") ? null : url;
    }

    /** Только звук песни (без картинки) и похожие треки. */
    public static CompletableFuture<Audio> audio(String url) {
        return audio(url, false);
    }

    public static CompletableFuture<Audio> audio(String url, boolean fresh) {
        return info(url, fresh).thenApplyAsync(info -> {
            String ua = YoutubeParsingHelper.getVisionOsUserAgent(LOC);
            AudioStream best = null;
            int bestScore = Integer.MIN_VALUE;
            for (AudioStream a : info.getAudioStreams()) {
                if (!a.isUrl() || a.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) continue;
                int sc = 0;
                if (a.getAudioTrackType() == null || a.getAudioTrackType() == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL) sc += 1000;
                int br = a.getAverageBitrate();
                sc += br > 0 && br <= 170 ? br : br > 170 ? 170 - (br - 170) : 50;     // ~128–160 кбит/с хватает с головой
                if (best == null || sc > bestScore) {
                    best = a;
                    bestScore = sc;
                }
            }
            String muxed = null;
            if (best == null) {               // раздельного звука нет — звук из общего потока
                for (VideoStream s : info.getVideoStreams()) {
                    if (s.isUrl() && s.getDeliveryMethod() == DeliveryMethod.PROGRESSIVE_HTTP) {
                        muxed = s.getContent();
                        break;
                    }
                }
                if (muxed == null) throw new java.util.concurrent.CompletionException(new IOException("no audio stream"));
            }
            String au = best != null ? best.getContent() : muxed;
            Source src = new Source(null, 0, 0, 0, 0, null, au, clen(au), ua, null, List.of(), 0);
            List<Vid> related = new ArrayList<>();
            for (InfoItem it : info.getRelatedItems()) {
                if (it instanceof StreamInfoItem s) {
                    Vid r = vid(s);
                    if (r != null && !r.live() && !r.shorts() && r.seconds() >= 50 && r.seconds() <= 900) related.add(r);
                }
            }
            return new Audio(src, info.getDuration(), related);
        }, POOL);
    }

    public static CompletableFuture<List<String>> suggest(String query) {
        return async(() -> {
            List<String> s = YT.getSuggestionExtractor().suggestionList(query);
            return s.size() > 6 ? s.subList(0, 6) : s;
        });
    }

    // ------------------------------------------------------------------ видео
    /** Страница видео; maxHeight — желаемое качество (360/480/720/1080). */
    public static CompletableFuture<Video> video(String url, int maxHeight) {
        return video(url, maxHeight, false);
    }

    /** fresh — ссылки на потоки устарели (403): страницу берём заново, мимо кэша. */
    public static CompletableFuture<Video> video(String url, int maxHeight, boolean fresh) {
        return info(url, fresh).thenApplyAsync(info -> {
            Source src = source(info, maxHeight);
            boolean vertical = src.height() > src.width() && src.width() > 0;
            Vid v = new Vid(info.getId(), info.getUrl(), info.getName(), info.getUploaderName(), info.getUploaderUrl(),
                    info.getDuration(), info.getViewCount(), info.getTextualUploadDate(), thumbFor(info.getId(), info.getThumbnails()),
                    info.getStreamType() == StreamType.LIVE_STREAM, best(info.getUploaderAvatars(), 48),
                    vertical || info.getUrl().contains("/shorts/"));
            List<Vid> related = new ArrayList<>();
            for (InfoItem it : info.getRelatedItems()) {
                if (it instanceof StreamInfoItem s) {
                    Vid r = vid(s);
                    if (r != null && !r.live()) related.add(r);
                }
            }
            String desc = info.getDescription() != null ? html(info.getDescription().content()) : "";
            List<Caption> caps = new ArrayList<>();
            for (SubtitlesStream st : info.getSubtitles()) {
                if (st.getFormat() != MediaFormat.VTT || !st.isUrl()) continue;
                String name = st.getDisplayLanguageName();
                caps.add(new Caption(st.getLanguageTag(), name != null ? name : st.getLanguageTag(), st.isAutoGenerated(), st.getContent()));
            }
            caps.sort(Comparator.comparing(Caption::auto).thenComparing(Caption::name));
            return new Video(v, desc, info.getLikeCount(), info.getUploaderSubscriberCount(), src, related, caps);
        }, POOL);
    }

    /**
     * Выбор потоков: видео без звука нужной высоты (сначала H.264 — его быстрее всего декодировать, потом VP9),
     * отдельно лучший звук. Если раздельных нет — общий поток со звуком. Трансляции — через HLS.
     */
    static Source source(StreamInfo info, int maxHeight) {
        String ua = YoutubeParsingHelper.getVisionOsUserAgent(LOC);
        List<Integer> heights = new ArrayList<>();
        VideoStream best = null;
        for (VideoStream s : info.getVideoOnlyStreams()) {
            if (!s.isUrl() || s.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) continue;
            int hgt = s.getHeight() > 0 ? s.getHeight() : parseHeight(s.getResolution());
            if (s.getWidth() > 0 && s.getHeight() > 0) hgt = Math.min(s.getWidth(), s.getHeight());   // вертикальные — по короткой стороне
            if (hgt <= 0) continue;
            if (!heights.contains(hgt)) heights.add(hgt);
            if (hgt > maxHeight) continue;
            if (best == null || score(s, hgt) > score(best, shortSide(best))) best = s;
        }
        heights.sort(Comparator.naturalOrder());
        AudioStream audio = null;
        for (AudioStream a : info.getAudioStreams()) {
            if (!a.isUrl() || a.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) continue;
            if (a.getAudioTrackType() != null && a.getAudioTrackType() != org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL
                    && audio != null) continue;
            if (audio == null || a.getAverageBitrate() > audio.getAverageBitrate() && a.getAverageBitrate() <= 192) audio = a;
        }
        if (best == null) {      // нет раздельных — общий поток (обычно 360p со звуком)
            VideoStream muxed = null;
            for (VideoStream s : info.getVideoStreams()) {
                if (!s.isUrl() || s.getDeliveryMethod() != DeliveryMethod.PROGRESSIVE_HTTP) continue;
                if (muxed == null || parseHeight(s.getResolution()) > parseHeight(muxed.getResolution())) muxed = s;
            }
            if (muxed != null) {
                int h = parseHeight(muxed.getResolution());
                return new Source(muxed.getContent(), clen(muxed.getContent()), muxed.getWidth(), h, muxed.getFps(), muxed.getCodec(),
                        muxed.getContent(), clen(muxed.getContent()), ua, null, heights, h);
            }
        }
        String hls = info.getHlsUrl();
        if (best == null) return new Source(null, 0, 0, 0, 0, null, null, 0, ua, hls != null && !hls.isEmpty() ? hls : null, heights, 0);
        int h = best.getHeight() > 0 ? best.getHeight() : parseHeight(best.getResolution());
        int w = best.getWidth() > 0 ? best.getWidth() : h * 16 / 9;
        int label = shortSide(best);
        return new Source(best.getContent(), clen(best.getContent()), w, h, best.getFps(), best.getCodec(),
                audio != null ? audio.getContent() : null, audio != null ? clen(audio.getContent()) : 0, ua, null, heights, label);
    }

    private static int shortSide(VideoStream s) {
        if (s.getWidth() > 0 && s.getHeight() > 0) return Math.min(s.getWidth(), s.getHeight());
        return s.getHeight() > 0 ? s.getHeight() : parseHeight(s.getResolution());
    }

    private static int score(VideoStream s, int h) {
        String c = s.getCodec() != null ? s.getCodec().toLowerCase(Locale.ROOT) : "";
        int codec = c.startsWith("avc") ? 3 : c.startsWith("vp9") || c.startsWith("vp09") ? 2 : 1;
        int fps = s.getFps() > 30 ? 0 : 1;          // 60 к/с — вдвое больше работы, берём только если иначе нечего
        return h * 10 + codec * 2 + fps;
    }

    private static final Pattern NUM = Pattern.compile("(\\d{3,4})p");

    private static int parseHeight(String res) {
        if (res == null) return 0;
        Matcher m = NUM.matcher(res);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** Длина файла из параметра clen ссылки (у YouTube он есть почти всегда). */
    static long clen(String url) {
        if (url == null) return 0;
        int i = url.indexOf("clen=");
        if (i < 0) return 0;
        int j = i + 5;
        while (j < url.length() && Character.isDigit(url.charAt(j))) j++;
        try {
            return Long.parseLong(url.substring(i + 5, j));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ каналы
    /** Имя и аватарка канала: одна загрузка страницы канала, без списка видео. */
    public record ChanMeta(String url, String name, String avatar) {}

    public static CompletableFuture<ChanMeta> channelMeta(String url) {
        return async(() -> {
            ChannelInfo info = ChannelInfo.getInfo(YT, url);
            return new ChanMeta(info.getUrl(), info.getName(), best(info.getAvatars(), 88));
        });
    }

    public static CompletableFuture<Channel> channel(String url, Object more) {
        return async(() -> {
            ChannelInfo info = ChannelInfo.getInfo(YT, url);
            ListLinkHandler videos = null;
            for (ListLinkHandler tab : info.getTabs()) {
                if (tab.getContentFilters().contains(ChannelTabs.VIDEOS)) {
                    videos = tab;
                    break;
                }
            }
            List<Vid> vids = new ArrayList<>();
            Page next = null;
            if (videos != null) {
                List<InfoItem> items;
                if (more instanceof Page page) {
                    ListExtractor.InfoItemsPage<InfoItem> p = ChannelTabInfo.getMoreItems(YT, videos, page);
                    items = p.getItems();
                    next = p.getNextPage();
                } else {
                    ChannelTabInfo tab = ChannelTabInfo.getInfo(YT, videos);
                    items = tab.getRelatedItems();
                    next = tab.getNextPage();
                }
                for (InfoItem it : items) {
                    if (it instanceof StreamInfoItem s) {
                        Vid v = vid(s);
                        if (v != null) vids.add(v);
                    }
                }
            }
            List<Tab> tabs = new ArrayList<>();
            for (ListLinkHandler tab : info.getTabs()) {
                for (String kind : List.of(ChannelTabs.VIDEOS, ChannelTabs.SHORTS, ChannelTabs.LIVESTREAMS, ChannelTabs.PLAYLISTS)) {
                    if (tab.getContentFilters().contains(kind)) tabs.add(new Tab(kind, tab));
                }
            }
            tabs.sort(Comparator.comparingInt(t -> List.of(ChannelTabs.VIDEOS, ChannelTabs.SHORTS, ChannelTabs.LIVESTREAMS, ChannelTabs.PLAYLISTS).indexOf(t.kind())));
            return new Channel(info.getUrl(), info.getName(), best(info.getAvatars(), 88), best(info.getBanners(), 480),
                    info.getSubscriberCount(), info.getDescription(), vids, Page.isValid(next) ? next : null, tabs);
        });
    }

    /**
     * Лента Shorts: поиск YouTube почти не отдаёт шортсы, поэтому берём каналы из выдачи по запросу и собираем
     * их вкладки «Shorts» вперемешку. more — оставшиеся каналы (для следующей порции).
     */
    @SuppressWarnings("unchecked")
    public static CompletableFuture<Feed> shorts(String query, Object more) {
        return async(() -> {
            List<String> channels;
            if (more instanceof List<?> rest) channels = new ArrayList<>((List<String>) rest);
            else {
                channels = new ArrayList<>();
                SearchQueryHandler q = YT.getSearchQHFactory().fromQuery(query, List.of(YoutubeSearchQueryHandlerFactory.VIDEOS), "");
                SearchInfo info = SearchInfo.getInfo(YT, q);
                List<InfoItem> items = new ArrayList<>(info.getRelatedItems());
                if (Page.isValid(info.getNextPage())) items.addAll(SearchInfo.getMoreItems(YT, q, info.getNextPage()).getItems());
                for (InfoItem it : items) {
                    if (it instanceof StreamInfoItem s && s.getUploaderUrl() != null && !channels.contains(s.getUploaderUrl())) channels.add(s.getUploaderUrl());
                }
            }
            List<List<Vid>> lists = new ArrayList<>();
            int taken = 0;
            while (!channels.isEmpty() && taken < 4) {
                String url = channels.remove(0);
                taken++;
                try {
                    ChannelInfo info = ChannelInfo.getInfo(YT, url);
                    for (ListLinkHandler tab : info.getTabs()) {
                        if (!tab.getContentFilters().contains(ChannelTabs.SHORTS)) continue;
                        List<Vid> vs = new ArrayList<>();
                        for (InfoItem it : ChannelTabInfo.getInfo(YT, tab).getRelatedItems()) {
                            if (it instanceof StreamInfoItem s) {
                                Vid v = vid(s);
                                if (v != null) vs.add(v.shorts() ? v : withShorts(v));
                            }
                        }
                        lists.add(vs);
                    }
                } catch (Exception ignored) {
                    // канал без шортсов или недоступен — пропускаем
                }
            }
            List<Vid> out = new ArrayList<>();
            for (int i = 0; i < 12; i++) for (List<Vid> l : lists) if (i < l.size()) out.add(l.get(i));
            return new Feed(out, List.of(), List.of(), channels.isEmpty() ? null : channels, null);
        });
    }

    /** Вкладка канала (видео / shorts / трансляции / плейлисты), с продолжением. */
    public static CompletableFuture<TabPage> channelTab(Object handler, Object more) {
        return async(() -> {
            ListLinkHandler h = (ListLinkHandler) handler;
            List<InfoItem> items;
            Page next;
            if (more instanceof Page page) {
                ListExtractor.InfoItemsPage<InfoItem> p = ChannelTabInfo.getMoreItems(YT, h, page);
                items = p.getItems();
                next = p.getNextPage();
            } else {
                ChannelTabInfo tab = ChannelTabInfo.getInfo(YT, h);
                items = tab.getRelatedItems();
                next = tab.getNextPage();
            }
            boolean shorts = h.getContentFilters().contains(ChannelTabs.SHORTS);
            List<Vid> vids = new ArrayList<>();
            List<Plist> lists = new ArrayList<>();
            for (InfoItem it : items) {
                if (it instanceof StreamInfoItem s) {
                    Vid v = vid(s);
                    if (v != null) vids.add(shorts && !v.shorts() ? withShorts(v) : v);
                } else if (it instanceof PlaylistInfoItem p) lists.add(plist(p));
            }
            return new TabPage(vids, lists, Page.isValid(next) ? next : null);
        });
    }

    // ------------------------------------------------------------------ плейлисты
    public static CompletableFuture<PlaylistPage> playlist(String url, Object more) {
        return async(() -> {
            List<StreamInfoItem> items;
            Page next;
            String name = null, channel = null;
            long count = -1;
            if (more instanceof Page page) {
                ListExtractor.InfoItemsPage<StreamInfoItem> p = PlaylistInfo.getMoreItems(YT, url, page);
                items = p.getItems();
                next = p.getNextPage();
            } else {
                PlaylistInfo info = PlaylistInfo.getInfo(YT, url);
                items = info.getRelatedItems();
                next = info.getNextPage();
                name = info.getName();
                channel = info.getUploaderName();
                count = info.getStreamCount();
            }
            List<Vid> vids = new ArrayList<>();
            for (StreamInfoItem s : items) {
                Vid v = vid(s);
                if (v != null) vids.add(v);
            }
            return new PlaylistPage(url, name, channel, count, vids, Page.isValid(next) ? next : null);
        });
    }

    // ------------------------------------------------------------------ комментарии
    /** Комментарии видео (more — продолжение) или ответы на комментарий (more — его repliesPage). */
    public static CompletableFuture<Comments> comments(String videoUrl, Object more) {
        return async(() -> {
            List<CommentsInfoItem> items;
            Page next;
            int count = -1;
            boolean disabled = false;
            if (more instanceof Page page) {
                ListExtractor.InfoItemsPage<CommentsInfoItem> p = CommentsInfo.getMoreItems(YT, videoUrl, page);
                items = p.getItems();
                next = p.getNextPage();
            } else {
                CommentsInfo info = CommentsInfo.getInfo(YT, videoUrl);
                items = info.getRelatedItems();
                next = info.getNextPage();
                count = info.getCommentsCount();
                disabled = info.isCommentsDisabled();
            }
            List<Comment> out = new ArrayList<>();
            for (CommentsInfoItem c : items) {
                String text = c.getCommentText() != null ? html(c.getCommentText().content()) : "";
                Page rp = c.getReplies();
                out.add(new Comment(c.getUploaderName(), best(c.getUploaderAvatars(), 48), c.getUploaderUrl(), text, c.getLikeCount(),
                        c.getTextualUploadDate(), c.getReplyCount(), Page.isValid(rp) ? rp : null, c.isPinned(), c.isHeartedByUploader(),
                        c.isChannelOwner()));
            }
            return new Comments(out, Page.isValid(next) ? next : null, count, disabled);
        });
    }

    // ------------------------------------------------------------------ субтитры
    /** Скачать и разобрать WebVTT в список реплик. */
    public static CompletableFuture<List<Cue>> cues(String url) {
        return async(() -> parseVtt(new String(Http.bytes(url, null, 20), java.nio.charset.StandardCharsets.UTF_8)));
    }

    private static final Pattern VTT_TIME = Pattern.compile("(?:(\\d+):)?(\\d{1,2}):(\\d{2})[.,](\\d{3})\\s*-->\\s*(?:(\\d+):)?(\\d{1,2}):(\\d{2})[.,](\\d{3})");

    static List<Cue> parseVtt(String vtt) {
        List<Cue> out = new ArrayList<>();
        String[] lines = vtt.replace("\r", "").split("\n");
        for (int i = 0; i < lines.length; i++) {
            Matcher m = VTT_TIME.matcher(lines[i]);
            if (!m.find()) continue;
            long a = ms(m.group(1), m.group(2), m.group(3), m.group(4)), b = ms(m.group(5), m.group(6), m.group(7), m.group(8));
            StringBuilder text = new StringBuilder();
            while (i + 1 < lines.length && !lines[i + 1].isEmpty()) {     // у автосубтитров первая строка — пробел
                String t = lines[++i].replaceAll("<[^>]+>", "").trim();
                if (t.isEmpty()) continue;
                if (text.length() > 0) text.append('\n');
                text.append(html(t));
            }
            String t = text.toString();
            // автосубтитры YouTube повторяют прошлую строку — оставляем только новое
            if (!out.isEmpty()) {
                Cue prev = out.get(out.size() - 1);
                if (t.startsWith(prev.text() + "\n")) t = t.substring(prev.text().length() + 1);
                if (t.equals(prev.text()) && a - prev.endMs() < 50) {
                    out.set(out.size() - 1, new Cue(prev.startMs(), b, prev.text()));
                    continue;
                }
            }
            if (!t.isBlank() && b > a) out.add(new Cue(a, b, t));
        }
        return out;
    }

    private static long ms(String h, String m, String s, String f) {
        return ((h != null ? Long.parseLong(h) : 0) * 3600 + Long.parseLong(m) * 60 + Long.parseLong(s)) * 1000 + Long.parseLong(f);
    }

    // ------------------------------------------------------------------ helpers
    private static Plist plist(PlaylistInfoItem p) {
        return new Plist(p.getUrl(), p.getName(), p.getUploaderName(), best(p.getThumbnails(), 320), p.getStreamCount());
    }

    private static Vid withShorts(Vid v) {
        return new Vid(v.id(), v.url(), v.title(), v.channel(), v.channelUrl(), v.seconds(), v.views(), v.ago(), v.thumb(), v.live(),
                v.avatar(), true);
    }

    /** HTML описаний и комментариев YouTube → обычный текст с переносами. */
    static String html(String s) {
        if (s == null) return "";
        return s.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("<[^>]+>", "").replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&#x27;", "'");
    }

    private static Vid vid(StreamInfoItem s) {
        String id = videoId(s.getUrl());
        if (id == null) return null;
        boolean live = s.getStreamType() == StreamType.LIVE_STREAM;
        if (s.getStreamType() == StreamType.AUDIO_STREAM || s.getStreamType() == StreamType.AUDIO_LIVE_STREAM) return null;
        boolean shorts = s.isShortFormContent() || s.getUrl().contains("/shorts/");
        return new Vid(id, s.getUrl(), s.getName(), s.getUploaderName(), s.getUploaderUrl(), s.getDuration(), s.getViewCount(),
                s.getTextualUploadDate(), thumbFor(id, s.getThumbnails()), live, best(s.getUploaderAvatars(), 48), shorts);
    }

    /** Обложка 320x180 в JPEG — стабильный адрес, который не зависит от формата ответа. */
    private static String thumbFor(String id, List<Image> imgs) {
        if (id != null && !id.isEmpty()) return "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
        return best(imgs, 320);
    }

    private static final Pattern ID = Pattern.compile("(?:v=|youtu\\.be/|shorts/|live/|embed/)([A-Za-z0-9_-]{11})");

    public static String videoId(String url) {
        if (url == null) return null;
        Matcher m = ID.matcher(url);
        return m.find() ? m.group(1) : null;
    }

    /** Картинка с шириной ближе всего к нужной (без webp-ссылок, если есть выбор). */
    private static String best(List<Image> imgs, int want) {
        if (imgs == null || imgs.isEmpty()) return null;
        Image best = null;
        for (Image i : imgs) {
            if (i.getUrl() == null) continue;
            if (best == null) {
                best = i;
                continue;
            }
            int d = Math.abs(width(i) - want), bd = Math.abs(width(best) - want);
            boolean webp = i.getUrl().contains(".webp"), bwebp = best.getUrl().contains(".webp");
            if (webp != bwebp ? bwebp : d < bd) best = i;
        }
        if (best == null) return null;
        String u = best.getUrl();
        return u.startsWith("//") ? "https:" + u : u;
    }

    private static int width(Image i) {
        return i.getWidth() > 0 ? i.getWidth() : i.getHeight() > 0 ? i.getHeight() * 16 / 9 : 320;
    }
}
