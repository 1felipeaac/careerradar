package com.careerradar.infrastructure.config;

import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JobSourceHttpConfig {

    @Bean
    public RestClientCustomizer jobSourceRestClientCustomizer(IngestionProperties properties) {
        ClientHttpRequestFactorySettings settings = ClientHttpRequestFactorySettings.defaults()
                .withConnectTimeout(properties.http().connectTimeout())
                .withReadTimeout(properties.http().readTimeout());
        return builder -> builder
                .requestFactory(ClientHttpRequestFactoryBuilder.detect().build(settings))
                .defaultHeader("User-Agent", "CareerRadar-JobCollector/1.0");
    }
}
