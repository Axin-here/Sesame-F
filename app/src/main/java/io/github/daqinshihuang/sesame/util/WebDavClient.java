package io.github.daqinshihuang.sesame.util;

import java.io.IOException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.Credentials;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 极简 WebDAV 客户端：只覆盖云备份需要的 MKCOL / PUT / PROPFIND / DELETE。
 * <p>坚果云、AList、自建 WebDAV 都按 RFC 4918 实现，这些方法足够。
 * 认证走 HTTP Basic（坚果云要求使用「应用密码」）。
 */
public final class WebDavClient {

    private static final String TAG = "WebDav";

    private static final MediaType XML = MediaType.parse("application/xml; charset=utf-8");
    private static final MediaType OCTET = MediaType.parse("application/octet-stream");

    /** PROPFIND 只取文件名与修改时间，Depth:1 列出直接子项 */
    private static final String PROPFIND_BODY =
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
                    + "<d:propfind xmlns:d=\"DAV:\"><d:prop>"
                    + "<d:displayname/><d:getlastmodified/><d:resourcetype/>"
                    + "</d:prop></d:propfind>";

    /** 命名空间前缀在不同服务端写法不一（d:href / D:href / href） */
    private static final Pattern HREF_PATTERN =
            Pattern.compile("(?i)<[a-z0-9]*:?href>([^<]+)</[a-z0-9]*:?href>");

    private final HttpUrl baseUrl;
    private final String authorization;
    private final OkHttpClient client;

    public WebDavClient(String url, String username, String password) throws IOException {
        String normalized = url == null ? "" : url.trim();
        if (!normalized.endsWith("/")) {
            normalized = normalized + "/";
        }
        HttpUrl parsed = HttpUrl.parse(normalized);
        if (parsed == null) {
            throw new IOException("WebDAV 地址格式不正确");
        }
        this.baseUrl = parsed;
        this.authorization = (username == null || username.isEmpty())
                ? null : Credentials.basic(username, password == null ? "" : password);
        this.client = HttpClientProvider.newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .callTimeout(120, TimeUnit.SECONDS)
                .build();
    }

    /** 连接与鉴权是否可用：对根目录发一次 Depth:0 的 PROPFIND */
    public void verify() throws IOException {
        Request request = new Request.Builder()
                .url(baseUrl)
                .method("PROPFIND", RequestBody.create(PROPFIND_BODY, XML))
                .header("Depth", "0")
                .header("Authorization", authorizationOrEmpty())
                .build();
        try (Response response = client.newCall(request).execute()) {
            checkAuth(response);
            if (!response.isSuccessful() && response.code() != 207) {
                throw new IOException("服务器返回 " + response.code());
            }
        }
    }

    /** 逐级创建目录；已存在（405）视为成功 */
    public void ensureDirectory(String relativeDir) throws IOException {
        String path = trimSlashes(relativeDir);
        if (path.isEmpty()) {
            return;
        }
        StringBuilder current = new StringBuilder();
        for (String segment : path.split("/")) {
            if (segment.isEmpty()) {
                continue;
            }
            if (current.length() > 0) {
                current.append('/');
            }
            current.append(segment);
            mkcol(current.toString());
        }
    }

    private void mkcol(String relative) throws IOException {
        Request request = new Request.Builder()
                .url(urlFor(relative))
                .method("MKCOL", RequestBody.create(new byte[0], null))
                .header("Authorization", authorizationOrEmpty())
                .build();
        try (Response response = client.newCall(request).execute()) {
            checkAuth(response);
            int code = response.code();
            // 201 新建成功；405 已存在；301/302 部分服务端会重定向到带斜杠的目录
            if (code == 201 || code == 204 || code == 200 || code == 301 || code == 302) {
                return;
            }
            if (code == 405) {
                return;
            }
            throw new IOException("创建目录失败：" + code);
        }
    }

    /** 上传文件（覆盖同名文件） */
    public void put(String relativePath, byte[] data) throws IOException {
        Request request = new Request.Builder()
                .url(urlFor(relativePath))
                .put(RequestBody.create(data, OCTET))
                .header("Authorization", authorizationOrEmpty())
                .build();
        try (Response response = client.newCall(request).execute()) {
            checkAuth(response);
            if (!response.isSuccessful()) {
                throw new IOException("上传失败：" + response.code());
            }
        }
    }

    /**
     * 列出目录下的文件名（不含子目录）。
     * <p>服务端不可用或解析失败时返回空表：调用方只用它做清理，不能因此让备份失败。
     */
    public List<String> listFiles(String relativeDir) {
        List<String> names = new ArrayList<>();
        Request request = new Request.Builder()
                .url(urlFor(relativeDir))
                .method("PROPFIND", RequestBody.create(PROPFIND_BODY, XML))
                .header("Depth", "1")
                .header("Authorization", authorizationOrEmpty())
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() && response.code() != 207) {
                return names;
            }
            String body = response.body() == null ? "" : response.body().string();
            Matcher matcher = HREF_PATTERN.matcher(body);
            while (matcher.find()) {
                String href = matcher.group(1);
                int slash = href.lastIndexOf('/');
                String name = slash >= 0 ? href.substring(slash + 1) : href;
                if (name.isEmpty()) {
                    // 目录自身（以 / 结尾）
                    continue;
                }
                try {
                    name = URLDecoder.decode(name, "UTF-8");
                } catch (Throwable ignored) {
                    // 解码失败就用原文
                }
                names.add(name);
            }
        } catch (Throwable t) {
            Log.debug(TAG + " 列出目录失败: " + t);
        }
        return names;
    }

    /** 删除文件；失败由调用方忽略 */
    public void delete(String relativePath) throws IOException {
        Request request = new Request.Builder()
                .url(urlFor(relativePath))
                .delete()
                .header("Authorization", authorizationOrEmpty())
                .build();
        try (Response response = client.newCall(request).execute()) {
            checkAuth(response);
            int code = response.code();
            if (!response.isSuccessful() && code != 404) {
                throw new IOException("删除失败：" + code);
            }
        }
    }

    private HttpUrl urlFor(String relative) {
        HttpUrl.Builder builder = baseUrl.newBuilder();
        for (String segment : trimSlashes(relative).split("/")) {
            if (!segment.isEmpty()) {
                builder.addPathSegment(segment);
            }
        }
        return builder.build();
    }

    private String authorizationOrEmpty() {
        return authorization == null ? "" : authorization;
    }

    private static void checkAuth(Response response) throws IOException {
        if (response.code() == 401 || response.code() == 403) {
            throw new IOException("认证失败（" + response.code() + "），请检查用户名与应用密码");
        }
    }

    private static String trimSlashes(String value) {
        if (value == null) {
            return "";
        }
        String path = value.trim();
        while (path.startsWith("/")) {
            path = path.substring(1);
        }
        while (path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    /** 供清理逻辑排序使用：按文件名倒序（时间戳前缀天然可比） */
    public static List<String> newestFirst(List<String> names) {
        List<String> copy = new ArrayList<>(names);
        Collections.sort(copy, Collections.reverseOrder());
        return copy;
    }
}
