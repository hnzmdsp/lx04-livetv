package com.lx04.livetv;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 源更新核心：拉取所有启用的订阅源、验证、合并，并按周自动发现新订阅源。 */
final class Updater {

    private static final int JOB_ID = 1001;
    private static final long WEEK_MS = 7L * 24 * 60 * 60 * 1000;

    private Updater() {
    }

    /** 必须在后台线程调用。 */
    static synchronized void update(Context c) {
        List<M3u.Channel> live = fetch(c, true);
        List<M3u.Channel> vod = fetch(c, false);
        Store.saveChannels(c, true, live);
        Store.saveChannels(c, false, vod);

        boolean needDiscover = Store.autoDiscover(c)
                && System.currentTimeMillis() - Store.lastDiscover(c) > WEEK_MS;
        if (needDiscover) {
            discover(c);
        }
        Store.touchUpdate(c);
        schedule(c);
    }

    private static List<M3u.Channel> fetch(Context c, boolean live) {
        List<Store.Source> sources = Store.loadSources(c, live);
        List<M3u.Channel> all = new ArrayList<>();
        boolean changed = false;
        for (Store.Source s : sources) {
            if (!s.enabled || s.url == null || s.url.trim().isEmpty()) {
                continue;
            }
            boolean ok = false;
            try {
                String text = Net.get(s.url, 20000);
                List<M3u.Channel> parsed = M3u.parse(text);
                if (!parsed.isEmpty()) {
                    all.addAll(parsed);
                    ok = true;
                }
            } catch (Exception ignored) {
                ok = false;
            }
            if (s.lastOk != ok) {
                changed = true;
                s.lastOk = ok;
            }
        }
        if (changed) {
            Store.saveSources(c, live, sources);
        }
        return M3u.merge(all);
    }

    /** 从 GitHub 仓库搜索结果中发现新的 m3u 订阅源，并逐个验证后才入库。 */
    private static void discover(Context c) {
        Set<String> found = new LinkedHashSet<>(Store.loadDiscovered(c));
        for (Store.Source s : Store.loadSources(c, true)) {
            if (s.url != null) {
                found.add(s.url.trim());
            }
        }
        try {
            String json = Net.get(Store.DEFAULT_DISCOVER_QUERY, 20000);
            JSONObject root = new JSONObject(json);
            JSONArray items = root.optJSONArray("items");
            if (items == null) {
                return;
            }
            String[] fileNames = {"index.m3u", "playlist.m3u", "iptv.m3u", "cn.m3u", "streams/cn.m3u"};
            for (int i = 0; i < items.length() && found.size() < 30; i++) {
                JSONObject repo = items.optJSONObject(i);
                if (repo == null) {
                    continue;
                }
                String fullName = repo.optString("full_name", "");
                String branch = repo.optString("default_branch", "master");
                if (fullName.isEmpty() || fullName.indexOf('/') < 0) {
                    continue;
                }
                for (String file : fileNames) {
                    String url = "https://raw.githubusercontent.com/" + fullName + "/" + branch + "/" + file;
                    if (found.contains(url)) {
                        continue;
                    }
                    try {
                        String head = Net.peek(url, 8000);
                        if (head.startsWith("#EXTM3U")) {
                            found.add(url);
                            break;
                        }
                    } catch (Exception ignored) {
                        // 该仓库没有这个文件名，继续试下一个
                    }
                    if (found.size() >= 30) {
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
            // GitHub API 限流或断网：保留上次发现结果，不影响已有源播放
        }

        List<String> result = new ArrayList<>(found);
        Store.saveDiscovered(c, result);

        if (Store.autoAdopt(c)) {
            List<Store.Source> sources = Store.loadSources(c, true);
            Set<String> existing = new LinkedHashSet<>();
            for (Store.Source s : sources) {
                existing.add(s.url);
            }
            int added = 0;
            for (String url : result) {
                if (added >= 5 || existing.contains(url)) {
                    continue;
                }
                Store.Source s = new Store.Source();
                s.url = url;
                s.name = "自动发现 " + (added + 1);
                s.enabled = true;
                sources.add(s);
                added++;
            }
            if (added > 0) {
                Store.saveSources(c, true, sources);
            }
        }
    }

    /** 注册周期任务；LX04 休眠时由系统唤醒，最短 15 分钟。 */
    static void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) {
                return;
            }
            long period = Math.max(15L * 60 * 1000, Store.getIntervalHours(c) * 3600L * 1000);
            JobInfo info = new JobInfo.Builder(JOB_ID, new ComponentName(c, UpdateJobService.class))
                    .setPeriodic(period)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            js.cancel(JOB_ID);
            js.schedule(info);
        } catch (Exception ignored) {
        }
    }
}
