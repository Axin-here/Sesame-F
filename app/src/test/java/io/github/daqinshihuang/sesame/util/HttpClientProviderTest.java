package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import java.util.concurrent.TimeUnit;

import org.junit.Test;

import okhttp3.OkHttpClient;

public class HttpClientProviderTest {

    @Test
    public void derivedClientsShareDispatcherAndConnectionPool() {
        OkHttpClient shared = HttpClientProvider.shared();
        OkHttpClient derived = HttpClientProvider.newBuilder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build();

        assertSame(shared.dispatcher(), derived.dispatcher());
        assertSame(shared.connectionPool(), derived.connectionPool());
        assertEquals(5000L, derived.connectTimeoutMillis());
        assertEquals(12000L, derived.readTimeoutMillis());
        assertEquals(10000L, shared.connectTimeoutMillis());
    }
}
