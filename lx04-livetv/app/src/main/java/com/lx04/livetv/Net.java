package com.lx04.livetv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** 极简网络工具：仅使用 JDK/Android 框架，无 OkHttp 等依赖。所有方法都必须放在后台线程调用。 */
final class Net {

    private static final String UA = "Mozilla/5.0 (Linux; Android 8.1; LX04) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Version/4.0 Chrome/70 Safari/537.36 LX04LiveTV/1.0";

    private Net() {
    }

    /** 下载文本内容，playlist 最大 8 MB，避免设备内存被超大列表拖垮。 */
    static String get(String urlString, int timeoutMs) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = open(urlString, timeoutMs);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 400) {
                throw new IOException("HTTP " + code + " for " + urlString);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            int total = 0;
            try (InputStream in = conn.getInputStream()) {
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > 8 * 1024 * 1024) {
                        throw new IOException("playlist too large: " + urlString);
                    }
                    out.write(buf, 0, n);
                }
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /** 只抓取开头少量字符，用于判断一个 URL 是否是 M3U 订阅文件。 */
    static String peek(String urlString, int timeoutMs) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = open(urlString, timeoutMs);
            conn.setRequestProperty("Range", "bytes=0-511");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 400) {
                throw new IOException("HTTP " + code + " for " + urlString);
            }
            byte[] buf = new byte[512];
            int n;
            try (InputStream in = conn.getInputStream()) {
                n = in.read(buf);
            }
            if (n <= 0) {
                return "";
            }
            return new String(buf, 0, n, StandardCharsets.UTF_8);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /** 轻量可用性探测：先 HEAD，不支持时改用 Range GET 只取 1 KB。 */
    static boolean isAlive(String urlString, int timeoutMs) {
        HttpURLConnection conn = null;
        try {
            conn = open(urlString, timeoutMs);
            conn.setRequestMethod("HEAD");
            int code = conn.getResponseCode();
            if (code >= 200 && code < 400) {
                return true;
            }
        } catch (Exception ignored) {
            // 很多源不支持 HEAD，继续用 Range GET 验证
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }

        try {
            conn = open(urlString, timeoutMs);
            conn.setRequestProperty("Range", "bytes=0-1023");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 400) {
                return false;
            }
            byte[] buf = new byte[256];
            int n;
            try (InputStream in = conn.getInputStream()) {
                n = in.read(buf);
            }
            if (n <= 0) {
                return false;
            }
            String head = new String(buf, 0, n, StandardCharsets.UTF_8);
            if (head.startsWith("#EXTM3U") || head.startsWith("{") || head.startsWith("[")) {
                return true;
            }
            // 流媒体地址通常返回二进制数据，非空即认为在线
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static HttpURLConnection open(String urlString, int timeoutMs) throws IOException {
        URL url = new URL(urlString.trim());
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Accept", "*/*");
        return conn;
    }
}
