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
        return aiRestClient(aiProperties.baseUrl(), aiProperties.apiKey(), aiProperties.requestTimeoutSeconds());
    }

    /**
     * A client for an OpenAI-compatible API. The bearer token is omitted when no key is set
     * (e.g. a local Ollama server, which needs none).
     */
    public static RestClient aiRestClient(String baseUrl, String apiKey, int timeoutSeconds) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        int timeoutMs = timeoutSeconds * 1000;
        requestFactory.setConnectTimeout(timeoutMs);
        requestFactory.setReadTimeout(timeoutMs);

        RestClient.Builder builder = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .defaultHeader("Content-Type", "application/json");
        if (apiKey != null && !apiKey.isBlank()) {
            builder.defaultHeader("Authorization", "Bearer " + apiKey);
        }
        return builder.build();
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
