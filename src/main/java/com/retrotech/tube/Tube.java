package com.retrotech.tube;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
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
    private static final YoutubeService YT = ServiceList.YouTube;
    private static final Localization LOC = new Localization("ru", "RU");
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "PearTube-net");
        t.setDaemon(true);
        return t;
    });
    private static volatile boolean ready;

    /** Видео в списке. */
    public record Vid(String id, String url, String title, String channel, String channelUrl, long seconds, long views,
                      String ago, String thumb, boolean live, String avatar) {}

    /** Канал в списке (из поиска). */
    public record Chan(String url, String name, String avatar, long subs, long videos) {}

    /** Страница ленты: элементы и то, как подгрузить следующую. */
    public record Feed(List<Vid> vids, List<Chan> chans, Object more, String suggestion) {}

    /** Выбранные для показа потоки. */
    public record Source(String videoUrl, long videoLength, int width, int height, int fps, String codec,
                         String audioUrl, long audioLength, String userAgent, String hlsUrl, List<Integer> heights) {}

    /** Страница видео. */
    public record Video(Vid vid, String description, long likes, long subs, Source source, List<Vid> related) {}

    /** Страница канала. */
    public record Channel(String url, String name, String avatar, String banner, long subs, String description,
                          List<Vid> vids, Object more) {}

    private Tube() {}

    public static synchronized void init() {
        if (ready) return;
        NewPipe.init(new TubeHttp(), LOC, new ContentCountry("RU"));
        ready = true;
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
            for (InfoItem it : items) {
                if (it instanceof StreamInfoItem s) {
                    Vid v = vid(s);
                    if (v != null) vids.add(v);
                } else if (withChannels && it instanceof ChannelInfoItem c) {
                    chans.add(new Chan(c.getUrl(), c.getName(), best(c.getThumbnails(), 88), c.getSubscriberCount(), c.getStreamCount()));
                }
            }
            return new Feed(vids, chans, Page.isValid(next) ? next : null, suggestion);
        });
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
        return async(() -> {
            StreamInfo info = StreamInfo.getInfo(YT, url);
            Vid v = new Vid(info.getId(), info.getUrl(), info.getName(), info.getUploaderName(), info.getUploaderUrl(),
                    info.getDuration(), info.getViewCount(), info.getTextualUploadDate(), thumbFor(info.getId(), info.getThumbnails()),
                    info.getStreamType() == StreamType.LIVE_STREAM, best(info.getUploaderAvatars(), 48));
            List<Vid> related = new ArrayList<>();
            for (InfoItem it : info.getRelatedItems()) {
                if (it instanceof StreamInfoItem s) {
                    Vid r = vid(s);
                    if (r != null && !r.live()) related.add(r);
                }
            }
            String desc = info.getDescription() != null ? info.getDescription().content() : "";
            desc = desc.replaceAll("<[^>]+>", " ").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ");
            return new Video(v, desc, info.getLikeCount(), info.getUploaderSubscriberCount(), source(info, maxHeight), related);
        });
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
            if (hgt <= 0) continue;
            if (!heights.contains(hgt)) heights.add(hgt);
            if (hgt > maxHeight) continue;
            if (best == null || score(s, hgt) > score(best, best.getHeight() > 0 ? best.getHeight() : parseHeight(best.getResolution()))) best = s;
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
                        muxed.getContent(), clen(muxed.getContent()), ua, null, heights);
            }
        }
        String hls = info.getHlsUrl();
        if (best == null) return new Source(null, 0, 0, 0, 0, null, null, 0, ua, hls != null && !hls.isEmpty() ? hls : null, heights);
        int h = best.getHeight() > 0 ? best.getHeight() : parseHeight(best.getResolution());
        int w = best.getWidth() > 0 ? best.getWidth() : h * 16 / 9;
        return new Source(best.getContent(), clen(best.getContent()), w, h, best.getFps(), best.getCodec(),
                audio != null ? audio.getContent() : null, audio != null ? clen(audio.getContent()) : 0, ua, null, heights);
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
            return new Channel(info.getUrl(), info.getName(), best(info.getAvatars(), 88), best(info.getBanners(), 480),
                    info.getSubscriberCount(), info.getDescription(), vids, Page.isValid(next) ? next : null);
        });
    }

    // ------------------------------------------------------------------ helpers
    private static Vid vid(StreamInfoItem s) {
        String id = videoId(s.getUrl());
        if (id == null) return null;
        boolean live = s.getStreamType() == StreamType.LIVE_STREAM;
        if (s.getStreamType() == StreamType.AUDIO_STREAM || s.getStreamType() == StreamType.AUDIO_LIVE_STREAM) return null;
        return new Vid(id, s.getUrl(), s.getName(), s.getUploaderName(), s.getUploaderUrl(), s.getDuration(), s.getViewCount(),
                s.getTextualUploadDate(), thumbFor(id, s.getThumbnails()), live, best(s.getUploaderAvatars(), 48));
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
