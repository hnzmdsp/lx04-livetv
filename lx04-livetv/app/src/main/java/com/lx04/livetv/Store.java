package com.lx04.livetv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 所有配置与频道缓存都存在 SharedPreferences，换源无需重新编译 APK。 */
final class Store {

    private static final String PREF = "lx04_livetv";

    private static final String LIVE_SOURCES = "live_sources";
    private static final String VOD_SOURCES = "vod_sources";
    private static final String LIVE_CACHE = "live_cache";
    private static final String VOD_CACHE = "vod_cache";
    private static final String INTERVAL_HOURS = "interval_hours";
    private static final String AUTO_DISCOVER = "auto_discover";
    private static final String AUTO_ADOPT = "auto_adopt";
    private static final String DISCOVERED = "discovered";
    private static final String LAST_UPDATE = "last_update";
    private static final String LAST_DISCOVER = "last_discover";

    static final String DEFAULT_DISCOVER_QUERY =
            "https://api.github.com/search/repositories?q=topic%3Aiptv-playlist&sort=updated&per_page=15";

    static final class Source {
        String url;
        String name;
        boolean enabled = true;
        boolean lastOk;

        JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("url", url);
                o.put("name", name == null ? "" : name);
                o.put("enabled", enabled);
                o.put("ok", lastOk);
            } catch (JSONException ignored) {
            }
            return o;
        }

        static Source fromJson(JSONObject o) {
            Source s = new Source();
            s.url = o.optString("url", "");
            s.name = o.optString("name", "");
            s.enabled = o.optBoolean("enabled", true);
            s.lastOk = o.optBoolean("ok", false);
            return s;
        }
    }

    private Store() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    static List<Source> loadSources(Context c, boolean live) {
        SharedPreferences p = prefs(c);
        String raw = p.getString(live ? LIVE_SOURCES : VOD_SOURCES, null);
        if (raw == null) {
            return defaultSources(live);
        }
        List<Source> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                list.add(Source.fromJson(a.getJSONObject(i)));
            }
        } catch (JSONException e) {
            return defaultSources(live);
        }
        return list;
    }

    static void saveSources(Context c, boolean live, List<Source> sources) {
        JSONArray a = new JSONArray();
        for (Source s : sources) {
            a.put(s.toJson());
        }
        prefs(c).edit().putString(live ? LIVE_SOURCES : VOD_SOURCES, a.toString()).apply();
    }

    static void saveChannels(Context c, boolean live, List<M3u.Channel> channels) {
        prefs(c).edit().putString(live ? LIVE_CACHE : VOD_CACHE, M3u.toJsonArray(channels).toString()).apply();
    }

    static List<M3u.Channel> loadChannels(Context c, boolean live) {
        String raw = prefs(c).getString(live ? LIVE_CACHE : VOD_CACHE, null);
        try {
            return M3u.fromJsonArray(raw == null ? new JSONArray() : new JSONArray(raw));
        } catch (JSONException e) {
            return new ArrayList<>();
        }
    }

    static int getIntervalHours(Context c) {
        return prefs(c).getInt(INTERVAL_HOURS, 12);
    }

    static void setIntervalHours(Context c, int hours) {
        prefs(c).edit().putInt(INTERVAL_HOURS, Math.max(1, Math.min(168, hours))).apply();
    }

    static boolean autoDiscover(Context c) {
        return prefs(c).getBoolean(AUTO_DISCOVER, false);
    }

    static void setAutoDiscover(Context c, boolean value) {
        prefs(c).edit().putBoolean(AUTO_DISCOVER, value).apply();
    }

    static boolean autoAdopt(Context c) {
        return prefs(c).getBoolean(AUTO_ADOPT, false);
    }

    static void setAutoAdopt(Context c, boolean value) {
        prefs(c).edit().putBoolean(AUTO_ADOPT, value).apply();
    }

    static List<String> loadDiscovered(Context c) {
        List<String> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString(DISCOVERED, "[]"));
            for (int i = 0; i < a.length(); i++) {
                list.add(a.optString(i));
            }
        } catch (JSONException ignored) {
        }
        return list;
    }

    static void saveDiscovered(Context c, List<String> urls) {
        JSONArray a = new JSONArray();
        for (String u : urls) {
            a.put(u);
        }
        prefs(c).edit().putString(DISCOVERED, a.toString())
                .putLong(LAST_DISCOVER, System.currentTimeMillis()).apply();
    }

    static long lastDiscover(Context c) {
        return prefs(c).getLong(LAST_DISCOVER, 0L);
    }

    static void touchUpdate(Context c) {
        prefs(c).edit().putLong(LAST_UPDATE, System.currentTimeMillis()).apply();
    }

    static long lastUpdate(Context c) {
        return prefs(c).getLong(LAST_UPDATE, 0L);
    }

    private static List<Source> defaultSources(boolean live) {
        List<Source> list = new ArrayList<>();
        if (live) {
            list.add(make("https://raw.githubusercontent.com/iptv-org/iptv/master/streams/cn_cctv.m3u",
                    "央视公开频道"));
            list.add(make("https://raw.githubusercontent.com/iptv-org/iptv/master/streams/cn.m3u",
                    "中国公开频道"));
        }
        return list;
    }

    private static Source make(String url, String name) {
        Source s = new Source();
        s.url = url;
        s.name = name;
        return s;
    }
}
