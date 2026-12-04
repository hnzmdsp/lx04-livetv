package com.lx04.livetv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** M3U/M3U8/TXT 解析与同名频道多线路合并。 */
final class M3u {

    static final class Channel {
        String name;
        String group = "";
        final List<String> urls = new ArrayList<>();

        void addUrl(String url) {
            if (url != null && !url.trim().isEmpty() && !urls.contains(url)) {
                if (urls.size() < 6) {
                    urls.add(url);
                }
            }
        }

        @Override
        public String toString() {
            return name + (urls.size() > 1 ? "  (" + urls.size() + " 线路)" : "");
        }

        JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("n", name);
                o.put("g", group);
                JSONArray a = new JSONArray();
                for (String u : urls) {
                    a.put(u);
                }
                o.put("u", a);
            } catch (JSONException ignored) {
            }
            return o;
        }

        static Channel fromJson(JSONObject o) {
            Channel c = new Channel();
            c.name = o.optString("n", "未命名");
            c.group = o.optString("g", "");
            JSONArray a = o.optJSONArray("u");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    c.addUrl(a.optString(i));
                }
            }
            return c;
        }
    }

    private M3u() {
    }

    /** 解析 m3u 文本；TXT 源格式“频道名,地址”也兼容。 */
    static List<Channel> parse(String text) {
        List<Channel> result = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return result;
        }
        String[] lines = text.split("\\r?\\n");
        String pendingName = null;
        String pendingGroup = "";
        for (String raw : lines) {
            String line = raw == null ? "" : raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.startsWith("#EXTINF:")) {
                String info = line.substring(line.indexOf(':') + 1);
                int comma = info.lastIndexOf(',');
                pendingName = comma >= 0 ? info.substring(comma + 1).trim() : info.trim();
                pendingGroup = attr(info, "group-title");
                continue;
            }
            if (line.startsWith("#EXTGRP:")) {
                pendingGroup = line.substring(8).trim();
                continue;
            }
            if (line.startsWith("#")) {
                continue;
            }
            String url = line;
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                // 兼容 TXT 源：频道名,地址
                int comma = url.lastIndexOf(',');
                if (comma > 0 && (url.substring(comma + 1).startsWith("http://")
                        || url.substring(comma + 1).startsWith("https://"))) {
                    pendingName = url.substring(0, comma).trim();
                    url = url.substring(comma + 1).trim();
                } else {
                    continue;
                }
            }
            if (pendingName == null || pendingName.isEmpty()) {
                pendingName = url.substring(url.lastIndexOf('/') + 1);
            }
            Channel c = new Channel();
            c.name = pendingName;
            c.group = pendingGroup == null ? "" : pendingGroup;
            c.addUrl(url);
            result.add(c);
            pendingName = null;
            pendingGroup = "";
        }
        return merge(result);
    }

    /** 按频道名合并同名线路，便于一个频道多个源自动切换。 */
    static List<Channel> merge(List<Channel> input) {
        Map<String, Channel> map = new LinkedHashMap<>();
        for (Channel c : input) {
            String key = normalize(c.name);
            Channel existing = map.get(key);
            if (existing == null) {
                map.put(key, c);
            } else {
                for (String u : c.urls) {
                    existing.addUrl(u);
                }
                if (existing.group.isEmpty() && !c.group.isEmpty()) {
                    existing.group = c.group;
                }
            }
        }
        return new ArrayList<>(map.values());
    }

    static JSONArray toJsonArray(List<Channel> channels) {
        JSONArray a = new JSONArray();
        for (Channel c : channels) {
            a.put(c.toJson());
        }
        return a;
    }

    static List<Channel> fromJsonArray(JSONArray a) {
        List<Channel> list = new ArrayList<>();
        if (a == null) {
            return list;
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) {
                list.add(Channel.fromJson(o));
            }
        }
        return list;
    }

    private static String normalize(String name) {
        return name == null ? "" : name.replaceAll("[\\s\\-_()（）\\[\\]]", "").toLowerCase(Locale.ROOT);
    }

    private static String attr(String info, String key) {
        String marker = key + "=\"";
        int start = info.indexOf(marker);
        if (start < 0) {
            return "";
        }
        start += marker.length();
        int end = info.indexOf('"', start);
        return end > start ? info.substring(start, end).trim() : "";
    }
}
