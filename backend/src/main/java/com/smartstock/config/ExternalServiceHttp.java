package com.smartstock.config;

import java.time.Duration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

/** Shared finite connect and response timeouts for external HTTP providers. */
public final class ExternalServiceHttp {
    private ExternalServiceHttp() { }

    public static ClientHttpRequestFactory boundedRequestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        return factory;
    }
}
