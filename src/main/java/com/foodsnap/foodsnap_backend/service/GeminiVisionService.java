package com.foodsnap.foodsnap_backend.service;

import com.foodsnap.foodsnap_backend.exception.AiAnalysisException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Service
public class GeminiVisionService {

    private static final Logger log = LoggerFactory.getLogger(GeminiVisionService.class);
    private static final String GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/";

    private static final String PROMPT = """
            You are a nutrition analysis assistant. Inspect the meal photo and identify every visible food item.
            Estimate portion size in grams and total calories, protein (g), carbs (g), fat (g), and fiber (g)
            for the visible portion of each item.

            Respond with ONLY a valid JSON object using this exact structure:
            {
              "title": "Short meal title (e.g., Masala Dosa with Chutney)",
              "items": [
                {
                  "foodName": "Food item name",
                  "quantity": 1,
                  "unit": "piece",
                  "estimatedGrams": 150,
                  "calories": 280,
                  "protein": 6.5,
                  "carbs": 42.0,
                  "fat": 9.5,
                  "fiber": 3.0,
                  "confidence": 0.88
                }
              ]
            }

            Rules:
            - All numbers must be non-negative.
            - quantity must be greater than 0.
            - confidence must be between 0 and 1.
            - If no food is clearly visible, return {"title": "Unrecognized meal", "items": []}.
            """;

    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;
    private final String apiKey;
    private final String model;
    private final long timeoutMs;
    private final int maxRetries;

    public GeminiVisionService(
            JsonMapper jsonMapper,
            @Value("${app.ai.api-key:}") String apiKey,
            @Value("${app.ai.model:gemini-4-hydrogen}") String model,
            @Value("${app.ai.timeout-ms:15000}") long timeoutMs,
            @Value("${app.ai.max-retries:2}") int maxRetries
    ) {
        this.jsonMapper = jsonMapper;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.model = model != null && !model.isBlank() ? model.trim() : "gemini-4-hydrogen";
        this.timeoutMs = Math.max(timeoutMs, 1000L);
        this.maxRetries = Math.max(maxRetries, 0);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(this.timeoutMs))
                .build();
    }

    public String getModel() {
        return model;
    }

    public GeminiAnalysisOutput analyze(byte[] imageBytes, String mimeType) {
        if (apiKey.isEmpty()) {
            throw new AiAnalysisException("AI_API_KEY is not configured on the server.");
        }

        String requestJson = buildRequestJson(imageBytes, mimeType);
        URI endpoint = URI.create(GEMINI_BASE_URL + model + ":generateContent");

        HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(requestJson))
                .build();

        String rawResponseBody = sendWithRetries(request);
        String modelTextJson = extractModelJson(rawResponseBody);
        GeminiMealPayload payload = parsePayload(modelTextJson);

        return new GeminiAnalysisOutput(payload, rawResponseBody);
    }

    private String buildRequestJson(byte[] imageBytes, String mimeType) {
        String encodedImage = Base64.getEncoder().encodeToString(imageBytes);
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of(
                        "parts", List.of(
                                Map.of("text", PROMPT),
                                Map.of("inline_data", Map.of(
                                        "mime_type", mimeType,
                                        "data", encodedImage
                                ))
                        )
                )),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.2
                )
        );
        return jsonMapper.writeValueAsString(body);
    }

    private String sendWithRetries(HttpRequest request) {
        AiAnalysisException lastError = null;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();

                if (status >= 200 && status < 300) {
                    return response.body();
                }

                String errorSummary = extractProviderErrorMessage(response.body(), status);
                if (status == 429 || status >= 500) {
                    lastError = new AiAnalysisException(errorSummary);
                    log.warn("Gemini transient error (attempt {}/{}): {}", attempt + 1, maxRetries + 1, errorSummary);
                    sleepBeforeRetry(attempt);
                    continue;
                }

                // Non-retryable 4xx (bad key, invalid model, malformed request)
                throw new AiAnalysisException(errorSummary);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new AiAnalysisException("Gemini request was interrupted.", ex);
            } catch (IOException ex) {
                lastError = new AiAnalysisException("Could not reach Gemini API: " + ex.getMessage(), ex);
                log.warn("Gemini I/O error (attempt {}/{}): {}", attempt + 1, maxRetries + 1, ex.getMessage());
                sleepBeforeRetry(attempt);
            }
        }

        throw lastError != null ? lastError : new AiAnalysisException("Gemini analysis failed.");
    }

    private void sleepBeforeRetry(int attempt) {
        if (attempt >= maxRetries) {
            return;
        }
        try {
            Thread.sleep(300L * (attempt + 1));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private String extractProviderErrorMessage(String body, int status) {
        try {
            JsonNode root = jsonMapper.readTree(body);
            JsonNode msgNode = root.path("error").path("message");
            if (!msgNode.isMissingNode() && !msgNode.isNull()) {
                return "Gemini API error (" + status + "): " + msgNode.asString();
            }
        } catch (RuntimeException ignored) {
            // Fall through to generic status message
        }
        return "Gemini API returned HTTP " + status + ".";
    }

    private String extractModelJson(String rawResponseBody) {
        JsonNode root = jsonMapper.readTree(rawResponseBody);
        JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
        if (textNode.isMissingNode() || textNode.isNull()) {
            throw new AiAnalysisException("Gemini did not return any analysis content.");
        }
        return stripCodeFence(textNode.asString());
    }

    private GeminiMealPayload parsePayload(String modelTextJson) {
        try {
            GeminiMealPayload parsed = jsonMapper.readValue(modelTextJson, GeminiMealPayload.class);
            if (parsed == null) {
                throw new AiAnalysisException("Gemini returned an empty nutrition payload.");
            }
            return parsed;
        } catch (RuntimeException ex) {
            throw new AiAnalysisException("Failed to parse Gemini nutrition response.", ex);
        }
    }

    static String stripCodeFence(String text) {
        if (text == null) {
            return "";
        }
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline >= 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
            trimmed = trimmed.trim();
        }
        return trimmed;
    }

    static BigDecimal nonNegativeScaled(BigDecimal value, int scale) {
        if (value == null || value.signum() < 0) {
            return BigDecimal.ZERO.setScale(scale, RoundingMode.HALF_UP);
        }
        return value.setScale(scale, RoundingMode.HALF_UP);
    }

    public record GeminiAnalysisOutput(GeminiMealPayload payload, String rawResponseJson) {
    }

    public record GeminiMealPayload(String title, List<GeminiFoodItem> items) {
    }

    public record GeminiFoodItem(
            String foodName,
            BigDecimal quantity,
            String unit,
            BigDecimal estimatedGrams,
            BigDecimal calories,
            BigDecimal protein,
            BigDecimal carbs,
            BigDecimal fat,
            BigDecimal fiber,
            BigDecimal confidence
    ) {
    }
}
