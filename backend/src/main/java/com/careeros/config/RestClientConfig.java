package com.careeros.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties({AiProperties.class, JobSearchProperties.class})
public class RestClientConfig {

    @Bean
    public RestClient openAiRestClient(AiProperties aiProperties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        int timeoutMs = aiProperties.requestTimeoutSeconds() * 1000;
        requestFactory.setConnectTimeout(timeoutMs);
        requestFactory.setReadTimeout(timeoutMs);

        return RestClient.builder()
                .baseUrl(aiProperties.baseUrl())
                .requestFactory(requestFactory)
                .defaultHeader("Authorization", "Bearer " + aiProperties.apiKey())
                .defaultHeader("Content-Type", "application/json")
                .build();
    }

    @Bean
    public RestClient jobSearchRestClient(JobSearchProperties jobSearchProperties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(15000);
        requestFactory.setReadTimeout(15000);

        return RestClient.builder()
                .baseUrl(jobSearchProperties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }
}
