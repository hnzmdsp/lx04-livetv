package com.lx04.livetv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private LinearLayout root;
    private FrameLayout content;
    private FrameLayout playerPane;
    private View livePane;
    private View vodPane;
    private View settingsPane;
    private Button[] tabs;

    private TextView liveStatus;
    private TextView vodStatus;
    private ListView liveList;
    private ListView vodList;
    private ArrayAdapter<M3u.Channel> liveAdapter;
    private ArrayAdapter<M3u.Channel> vodAdapter;

    private EditText liveEdit;
    private EditText vodEdit;
    private EditText intervalEdit;
    private CheckBox discoverBox;
    private CheckBox adoptBox;

    private VideoView video;
    private TextView playerTitle;
    private MediaController controller;
    private List<String> playingUrls;
    private String playingName;
    private int playingIndex;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        Updater.schedule(this);
        reloadLists();

        if (Store.loadChannels(this, true).isEmpty() && Store.loadChannels(this, false).isEmpty()) {
            runUpdate();
        }
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(245, 246, 248));

        String[] names = {"直播", "点播", "设置"};
        LinearLayout tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabs = new Button[3];
        for (int i = 0; i < 3; i++) {
            tabs[i] = new Button(this);
            tabs[i].setText(names[i]);
            tabs[i].setTextSize(16f);
            final int index = i;
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showTab(index);
                }
            });
            tabBar.addView(tabs[i], new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(tabBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        content = new FrameLayout(this);
        livePane = makeListPane(true);
        vodPane = makeListPane(false);
        settingsPane = makeSettingsPane();
        content.addView(livePane, matchParent());
        content.addView(vodPane, matchParent());
        content.addView(settingsPane, matchParent());
        root.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        playerPane = buildPlayer();
        root.addView(playerPane, matchParent());
        playerPane.setVisibility(View.GONE);

        setContentView(root);
        showTab(0);
    }

    private ViewGroup.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private View makeListPane(final boolean live) {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setPadding(12, 8, 12, 8);

        TextView status = new TextView(this);
        status.setTextSize(14f);
        status.setTextColor(Color.rgb(90, 96, 106));
        status.setPadding(4, 4, 4, 10);
        pane.addView(status);
        if (live) {
            liveStatus = status;
        } else {
            vodStatus = status;
        }

        ListView list = new ListView(this);
        list.setCacheColorHint(Color.TRANSPARENT);
        pane.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                0, 1f));
        ArrayAdapter<M3u.Channel> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_1, new ArrayList<M3u.Channel>());
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                M3u.Channel c = (M3u.Channel) parent.getItemAtPosition(position);
                play(c);
            }
        });
        if (live) {
            liveList = list;
            liveAdapter = adapter;
        } else {
            vodList = list;
            vodAdapter = adapter;
        }

        Button refresh = new Button(this);
        refresh.setText(live ? "更新直播源" : "更新点播源");
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runUpdate();
            }
        });
        pane.addView(refresh, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return pane;
    }

    private View makeSettingsPane() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(12, 8, 12, 16);

        box.addView(label("直播源（每行一个地址；行首加 # 表示停用；可用 名称|地址 格式）"));
        liveEdit = new EditText(this);
        liveEdit.setTextSize(14f);
        liveEdit.setMinHeight(180);
        liveEdit.setHint("https://example.com/live.m3u");
        box.addView(fullWidth(liveEdit));

        box.addView(label("点播源（每行一个 M3U/M3U8 地址，内容为影片名,播放地址）"));
        vodEdit = new EditText(this);
        vodEdit.setTextSize(14f);
        vodEdit.setMinHeight(120);
        box.addView(fullWidth(vodEdit));

        box.addView(label("自动检查间隔（小时，1-168）"));
        intervalEdit = new EditText(this);
        intervalEdit.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        box.addView(fullWidth(intervalEdit));

        discoverBox = new CheckBox(this);
        discoverBox.setText("每周自动发现新的在线订阅源（GitHub 公开仓库）");
        box.addView(discoverBox);
        adoptBox = new CheckBox(this);
        adoptBox.setText("把发现的源自动加入直播列表（建议先手动检查）");
        box.addView(adoptBox);

        Button save = new Button(this);
        save.setText("保存并立即更新");
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveSettings();
                runUpdate();
            }
        });
        box.addView(fullWidth(save));

        Button check = new Button(this);
        check.setText("立即更新（不保存修改）");
        check.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                runUpdate();
            }
        });
        box.addView(fullWidth(check));

        Button found = new Button(this);
        found.setText("查看已发现的新源");
        found.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDiscovered();
            }
        });
        box.addView(fullWidth(found));

        TextView note = new TextView(this);
        note.setTextSize(12f);
        note.setTextColor(Color.rgb(120, 126, 136));
        note.setText("说明：本软件只是播放器，不内置任何频道内容。仅添加你有权访问的合法源。\n"
                + "换源不需要重装 APK，改这里保存即可；源失效时会自动探测并跳过。");
        note.setPadding(4, 12, 4, 4);
        box.addView(note);

        scroll.addView(box, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13f);
        t.setTextColor(Color.rgb(70, 76, 86));
        t.setPadding(4, 10, 4, 4);
        return t;
    }

    private LinearLayout.LayoutParams fullWidth(View v) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private FrameLayout buildPlayer() {
        FrameLayout pane = new FrameLayout(this);
        pane.setBackgroundColor(Color.BLACK);

        video = new VideoView(this);
        pane.addView(video, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        controller = new MediaController(this);
        video.setMediaController(controller);

        playerTitle = new TextView(this);
        playerTitle.setTextColor(Color.WHITE);
        playerTitle.setTextSize(16f);
        playerTitle.setShadowLayer(3f, 1f, 1f, Color.BLACK);
        FrameLayout.LayoutParams titleLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.gravity = Gravity.TOP | Gravity.START;
        titleLp.setMargins(16, 12, 16, 12);
        pane.addView(playerTitle, titleLp);

        Button back = new Button(this);
        back.setText("返回");
        FrameLayout.LayoutParams backLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        backLp.gravity = Gravity.TOP | Gravity.END;
        backLp.setMargins(12, 8, 12, 8);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                exitPlayer();
            }
        });
        pane.addView(back, backLp);
        return pane;
    }

    private void showTab(int index) {
        livePane.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
        vodPane.setVisibility(index == 1 ? View.VISIBLE : View.GONE);
        settingsPane.setVisibility(index == 2 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setEnabled(i != index);
        }
        if (index == 2) {
            syncSettingsUi();
        }
    }

    private void syncSettingsUi() {
        liveEdit.setText(sourcesToText(Store.loadSources(this, true)));
        vodEdit.setText(sourcesToText(Store.loadSources(this, false)));
        intervalEdit.setText(String.valueOf(Store.getIntervalHours(this)));
        discoverBox.setChecked(Store.autoDiscover(this));
        adoptBox.setChecked(Store.autoAdopt(this));
    }

    private String sourcesToText(List<Store.Source> sources) {
        StringBuilder sb = new StringBuilder();
        for (Store.Source s : sources) {
            if (!s.enabled) {
                sb.append('#');
            }
            if (s.name != null && !s.name.isEmpty()) {
                sb.append(s.name).append('|');
            }
            sb.append(s.url).append('\n');
        }
        return sb.toString();
    }

    private void saveSettings() {
        Store.saveSources(this, true, textToSources(liveEdit.getText().toString()));
        Store.saveSources(this, false, textToSources(vodEdit.getText().toString()));
        try {
            Store.setIntervalHours(this, Integer.parseInt(intervalEdit.getText().toString().trim()));
        } catch (Exception e) {
            Store.setIntervalHours(this, 12);
        }
        Store.setAutoDiscover(this, discoverBox.isChecked());
        Store.setAutoAdopt(this, adoptBox.isChecked());
        Updater.schedule(this);
        Toast.makeText(this, "设置已保存", Toast.LENGTH_SHORT).show();
    }

    private List<Store.Source> textToSources(String text) {
        Map<String, Store.Source> old = new HashMap<>();
        List<Store.Source> existing = new ArrayList<>();
        // 从当前配置继承 lastOk 状态，避免每次编辑都重新验证全部源
        for (Store.Source s : Store.loadSources(this, true)) {
            old.put(s.url, s);
        }
        for (Store.Source s : Store.loadSources(this, false)) {
            old.put(s.url, s);
        }
        List<Store.Source> result = new ArrayList<>();
        String[] lines = text == null ? new String[0] : text.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw == null ? "" : raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            boolean enabled = true;
            if (line.startsWith("#")) {
                enabled = false;
                line = line.substring(1).trim();
            }
            String name = "";
            int bar = line.indexOf('|');
            if (bar > 0) {
                name = line.substring(0, bar).trim();
                line = line.substring(bar + 1).trim();
            }
            if (!line.startsWith("http://") && !line.startsWith("https://")) {
                continue;
            }
            Store.Source s = old.containsKey(line) ? old.get(line) : new Store.Source();
            s.url = line;
            s.name = name.isEmpty() ? s.name : name;
            s.enabled = enabled;
            result.add(s);
            existing.add(s);
        }
        return result;
    }

    private void runUpdate() {
        Toast.makeText(this, "正在更新源，请稍候…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Updater.update(getApplicationContext());
                } catch (Throwable ignored) {
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        reloadLists();
                        Toast.makeText(MainActivity.this, "更新完成", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }, "lx04-manual-update").start();
    }

    private void reloadLists() {
        List<M3u.Channel> live = Store.loadChannels(this, true);
        List<M3u.Channel> vod = Store.loadChannels(this, false);
        liveAdapter.clear();
        liveAdapter.addAll(live);
        liveAdapter.notifyDataSetChanged();
        vodAdapter.clear();
        vodAdapter.addAll(vod);
        vodAdapter.notifyDataSetChanged();
        liveStatus.setText("直播：" + live.size() + " 个频道 · " + statusSuffix());
        vodStatus.setText("点播：" + vod.size() + " 个节目 · " + statusSuffix());
    }

    private String statusSuffix() {
        long t = Store.lastUpdate(this);
        if (t == 0) {
            return "尚未更新";
        }
        return "上次更新 " + new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date(t));
    }

    private void play(M3u.Channel channel) {
        if (channel == null || channel.urls.isEmpty()) {
            Toast.makeText(this, "该频道没有可用地址", Toast.LENGTH_SHORT).show();
            return;
        }
        playingUrls = new ArrayList<>(channel.urls);
        playingName = channel.name;
        playingIndex = 0;
        content.setVisibility(View.GONE);
        playerPane.setVisibility(View.VISIBLE);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        playCurrent();
    }

    private void playCurrent() {
        if (playingUrls == null || playingIndex >= playingUrls.size()) {
            Toast.makeText(this, "所有线路均无法播放", Toast.LENGTH_LONG).show();
            exitPlayer();
            return;
        }
        final String url = playingUrls.get(playingIndex);
        playerTitle.setText(playingName + " · 线路 " + (playingIndex + 1) + "/" + playingUrls.size());
        video.stopPlayback();
        video.setVideoPath(url);
        video.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                video.start();
                controller.show(4000);
            }
        });
        video.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                playingIndex++;
                playCurrent();
                return true;
            }
        });
        video.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                exitPlayer();
            }
        });
    }

    private void exitPlayer() {
        video.stopPlayback();
        playerPane.setVisibility(View.GONE);
        content.setVisibility(View.VISIBLE);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    private void showDiscovered() {
        final List<String> urls = Store.loadDiscovered(this);
        if (urls.isEmpty()) {
            Toast.makeText(this, "暂无发现结果，请先开启自动发现并执行更新", Toast.LENGTH_LONG).show();
            return;
        }
        CharSequence[] items = urls.toArray(new CharSequence[0]);
        final boolean[] checked = new boolean[urls.size()];
        new AlertDialog.Builder(this)
                .setTitle("发现的新源（勾选后加入）")
                .setMultiChoiceItems(items, checked, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which, boolean isChecked) {
                        checked[which] = isChecked;
                    }
                })
                .setPositiveButton("加入直播源", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        List<Store.Source> sources = Store.loadSources(MainActivity.this, true);
                        int added = 0;
                        for (int i = 0; i < checked.length; i++) {
                            if (!checked[i]) {
                                continue;
                            }
                            boolean exists = false;
                            for (Store.Source s : sources) {
                                if (s.url.equals(urls.get(i))) {
                                    exists = true;
                                    break;
                                }
                            }
                            if (!exists) {
                                Store.Source s = new Store.Source();
                                s.url = urls.get(i);
                                s.name = "发现源 " + (i + 1);
                                s.enabled = true;
                                sources.add(s);
                                added++;
                            }
                        }
                        if (added > 0) {
                            Store.saveSources(MainActivity.this, true, sources);
                            runUpdate();
                        } else {
                            Toast.makeText(MainActivity.this, "没有新增源", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        if (playerPane.getVisibility() == View.VISIBLE) {
            exitPlayer();
        } else {
            super.onBackPressed();
        }
    }
}
