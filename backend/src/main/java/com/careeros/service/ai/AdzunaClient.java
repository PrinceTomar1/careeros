package com.careeros.service.ai;

import com.careeros.config.JobSearchProperties;
import com.careeros.dto.job.JobSearchResultDto;
import com.careeros.exception.ApiExceptions.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Thin wrapper around the Adzuna job search API (https://developer.adzuna.com/) —
 * a real job aggregator with genuine apply-redirect URLs, free tier, no billing.
 */
@Component
public class AdzunaClient {

    private static final Logger log = LoggerFactory.getLogger(AdzunaClient.class);

    private final RestClient restClient;
    private final JobSearchProperties properties;

    public AdzunaClient(RestClient jobSearchRestClient, JobSearchProperties properties) {
        this.restClient = jobSearchRestClient;
        this.properties = properties;
    }

    public boolean isConfigured() {
        return properties.appId() != null && !properties.appId().isBlank()
                && properties.appKey() != null && !properties.appKey().isBlank();
    }

    public List<JobSearchResultDto> search(String query, String location, int resultsPerPage) {
        if (!isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Real job search is not configured (missing ADZUNA_APP_ID/ADZUNA_APP_KEY).");
        }
        try {
            StringBuilder uri = new StringBuilder("/jobs/")
                    .append(properties.country())
                    .append("/search/1?app_id=").append(properties.appId())
                    .append("&app_key=").append(properties.appKey())
                    .append("&results_per_page=").append(Math.max(1, Math.min(20, resultsPerPage)))
                    .append("&what=").append(java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8))
                    .append("&content-type=application/json");
            if (location != null && !location.isBlank()) {
                uri.append("&where=").append(java.net.URLEncoder.encode(location, java.nio.charset.StandardCharsets.UTF_8));
            }

            JsonNode response = restClient.get().uri(uri.toString()).retrieve().body(JsonNode.class);
            if (response == null || !response.has("results")) {
                return List.of();
            }

            List<JobSearchResultDto> results = new ArrayList<>();
            for (JsonNode node : response.get("results")) {
                results.add(new JobSearchResultDto(
                        textOrNull(node, "title"),
                        node.path("company").path("display_name").asText(null),
                        node.path("location").path("display_name").asText(null),
                        textOrNull(node, "description"),
                        textOrNull(node, "redirect_url"),
                        decimalOrNull(node, "salary_min"),
                        decimalOrNull(node, "salary_max"),
                        node.path("category").path("label").asText(null),
                        textOrNull(node, "created")
                ));
            }
            return results;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Adzuna job search failed", e);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Couldn't reach the job search provider right now. Please try again.");
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private static BigDecimal decimalOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : BigDecimal.valueOf(value.asDouble());
    }
}
