package io.github.daqinshihuang.sesame.util;

import java.util.concurrent.TimeUnit;

import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;

/** 应用级 OkHttp 基础客户端；派生客户端通过 newBuilder 共用调度器与连接池。 */
public final class HttpClientProvider {

    private static final OkHttpClient SHARED = new OkHttpClient.Builder()
            .connectionPool(new ConnectionPool(8, 5, TimeUnit.MINUTES))
            .build();

    private HttpClientProvider() {
    }

    /** 默认超时即可满足需求的调用方直接复用同一实例。 */
    public static OkHttpClient shared() {
        return SHARED;
    }

    /** 需要独立超时的调用方使用派生 builder，连接池与调度器仍保持共享。 */
    public static OkHttpClient.Builder newBuilder() {
        return SHARED.newBuilder();
    }
}
