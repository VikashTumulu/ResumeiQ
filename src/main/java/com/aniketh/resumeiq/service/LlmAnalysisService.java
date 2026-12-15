package com.aniketh.resumeiq.service;

import com.aniketh.resumeiq.exception.LlmUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

@Service
public class LlmAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(LlmAnalysisService.class);

    private static final int MAX_RETRIES = 2;
    private static final Duration FIRST_BACKOFF = Duration.ofSeconds(2);
    private static final Duration MAX_BACKOFF = Duration.ofSeconds(8);
    private static final Duration ATTEMPT_TIMEOUT = Duration.ofSeconds(40);
    private static final Duration OVERALL_TIMEOUT = Duration.ofSeconds(100);

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.model:gemini-3.6-flash}")
    private String primaryModel;

    @Value("${gemini.fallback-model:}")
    private String fallbackModel;

    @Value("${gemini.temperature:}")
    private String temperatureSetting;

    private final WebClient webClient = WebClient.builder()
            .baseUrl("https://generativelanguage.googleapis.com")
            .build();

    private final ObjectMapper objectMapper = new ObjectMapper();

    public String getAnalysis(String resumeText, String jobDescription) {
        String systemPrompt = PromptTemplates.SYSTEM_PROMPT;
        String userPrompt = PromptTemplates.buildUserPrompt(resumeText, jobDescription);

        Map<String, Object> requestBody = buildRequestBody(systemPrompt, userPrompt);

        try {
            return callModel(primaryModel, requestBody);
        } catch (GeminiApiException primaryError) {
            logApiError(primaryModel, primaryError);

            if (shouldFallback(primaryError) && hasDistinctFallback()) {
                log.warn("Primary model '{}' failed with status {}. Trying fallback model '{}'.",
                        primaryModel, primaryError.getStatus(), fallbackModel);
                try {
                    return callModel(fallbackModel, requestBody);
                } catch (GeminiApiException fallbackError) {
                    logApiError(fallbackModel, fallbackError);
                    throw toServiceException(fallbackError);
                }
            }
            throw toServiceException(primaryError);
        }
    }

    private Map<String, Object> buildRequestBody(String systemPrompt, String userPrompt) {
        Map<String, Object> body = new LinkedHashMap<>();

        body.put("system_instruction", Map.of(
                "parts", List.of(Map.of("text", systemPrompt))
        ));

        body.put("contents", List.of(
                Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", userPrompt))
                )
        ));

        Double temperature = parseTemperature();
        if (temperature != null) {
            body.put("generationConfig", Map.of("temperature", temperature));
        }
        return body;
    }

    private Double parseTemperature() {
        if (temperatureSetting == null || temperatureSetting.isBlank()) {
            return null;
        }
        try {
            return Double.parseDouble(temperatureSetting.trim());
        } catch (NumberFormatException e) {
            log.warn("Ignoring invalid gemini.temperature value '{}'", temperatureSetting);
            return null;
        }
    }

    private String callModel(String model, Map<String, Object> requestBody) {
        String rawResponse = webClient.post()
                .uri("/v1beta/models/{model}:generateContent", model)
                .header("x-goog-api-key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .bodyValue(requestBody)
                .retrieve()
                .onStatus(status -> status.isError(), response ->
                        response.bodyToMono(String.class)
                                .defaultIfEmpty("")
                                .map(errBody -> new GeminiApiException(
                                        response.statusCode().value(), errBody)))
                .bodyToMono(String.class)
                .timeout(ATTEMPT_TIMEOUT)
                .onErrorMap(TimeoutException.class,
                        e -> new GeminiApiException(504, "Timed out waiting for Gemini"))
                .retryWhen(Retry.backoff(MAX_RETRIES, FIRST_BACKOFF)
                        .maxBackoff(MAX_BACKOFF)
                        .filter(LlmAnalysisService::isRetryable)
                        .doBeforeRetry(signal -> log.warn(
                                "Retrying Gemini call to '{}' (retry {}) after: {}",
                                model, signal.totalRetries() + 1,
                                signal.failure().getMessage()))
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                .onErrorMap(WebClientRequestException.class,
                        e -> new GeminiApiException(503, "Could not reach Gemini: " + e.getMessage()))
                .block(OVERALL_TIMEOUT);

        if (rawResponse == null || rawResponse.isBlank()) {
            throw new IllegalStateException("Gemini returned an empty response");
        }

        log.debug("Gemini raw response from '{}': {}", model, rawResponse);
        log.info("Gemini call to '{}' succeeded", model);

        return extractTextFromResponse(rawResponse);
    }

    private String extractTextFromResponse(String rawResponse) {
        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            JsonNode candidate = root.path("candidates").path(0);

            StringBuilder text = new StringBuilder();
            for (JsonNode part : candidate.path("content").path("parts")) {
                text.append(part.path("text").asText(""));
            }

            if (text.length() == 0) {
                String finishReason = candidate.path("finishReason").asText("unknown");
                String blockReason = root.path("promptFeedback").path("blockReason").asText("none");
                throw new IllegalStateException(
                        "Gemini returned no text (finishReason=" + finishReason
                                + ", blockReason=" + blockReason + ")");
            }
            return text.toString();
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse Gemini response: " + rawResponse, e);
        }
    }

    private static boolean isRetryable(Throwable ex) {
        if (ex instanceof WebClientRequestException) {
            return true;
        }
        if (ex instanceof GeminiApiException g) {
            return isRetryableStatus(g.getStatus());
        }
        return false;
    }

    private static boolean isRetryableStatus(int status) {
        return status == 429 || status == 500 || status == 502
                || status == 503 || status == 504;
    }

    private boolean shouldFallback(GeminiApiException e) {
        return isRetryableStatus(e.getStatus()) || e.getStatus() == 404;
    }

    private boolean hasDistinctFallback() {
        return fallbackModel != null
                && !fallbackModel.isBlank()
                && !fallbackModel.equals(primaryModel);
    }

    private void logApiError(String model, GeminiApiException e) {
        log.error("Gemini API error {} (model {}): {}", e.getStatus(), model, e.getBody());
    }

    private RuntimeException toServiceException(GeminiApiException e) {
        if (isRetryableStatus(e.getStatus())) {
            return new LlmUnavailableException ("The AI service is busy right now. Please try again in a minute.", e);
        }
        return new IllegalStateException(
                "AI analysis failed (Gemini status " + e.getStatus() + "). Check the server logs.", e);
    }

    static class GeminiApiException extends RuntimeException {
        private final int status;
        private final String body;

        GeminiApiException(int status, String body) {
            super("Gemini API error " + status);
            this.status = status;
            this.body = body;
        }

        int getStatus() {
            return status;
        }

        String getBody() {
            return body;
        }
    }
}