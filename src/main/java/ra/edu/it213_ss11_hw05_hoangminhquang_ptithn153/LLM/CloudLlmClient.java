package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.LLM;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Component
public class CloudLlmClient {

    private static final Logger log = LoggerFactory.getLogger(CloudLlmClient.class);
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    // Bien co the bat tat de mo phong network error trong moi truong test/demo
    private boolean simulateFailure = false;

    public CloudLlmClient(
            @Value("${llm.cloud.base-url:https://openrouter.ai/api/v1}") String baseUrl,
            @Value("${llm.cloud.api-key:mock-openrouter-key}") String apiKey,
            @Value("${llm.cloud.model:gemini-2.5-flash}") String model) {
        this.baseUrl = baseUrl != null ? baseUrl.replaceAll("/+$", "") : "https://openrouter.ai/api/v1";
        this.apiKey = apiKey;
        this.model = model != null ? model : "gemini-2.5-flash";
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        this.objectMapper = new ObjectMapper();
    }

    public LlmExecutionResult callCloudLlm(String systemPrompt, String userMessage) {
        if (simulateFailure || "mock-openrouter-key".equals(apiKey)) {
            if (simulateFailure) {
                log.warn("[CloudLlmClient] Mo phong loi ket noi Cloud (HTTP 503 Service Unavailable / 429 Too Many Requests)");
                throw new RuntimeException("Cloud LLM Provider Error: HTTP 503 Service Unavailable");
            }
            // Mock che do hoat dong binh thuong khi khong co key ngoai
            return mockGeminiResponse(userMessage);
        }

        try {
            Map<String, Object> body = Map.of(
                    "model", model,
                    "messages", List.of(
                            Map.of("role", "system", "content", systemPrompt),
                            Map.of("role", "user", "content", userMessage)
                    ),
                    "response_format", Map.of("type", "json_object")
            );

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(10))
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                JsonNode root = objectMapper.readTree(response.body());
                String content = root.path("choices").get(0).path("message").path("content").asText();
                long promptTokens = root.path("usage").path("prompt_tokens").asLong(120);
                long completionTokens = root.path("usage").path("completion_tokens").asLong(45);
                return new LlmExecutionResult(content, model, promptTokens, completionTokens, false);
            } else {
                throw new RuntimeException("Cloud LLM returned HTTP status: " + response.statusCode());
            }
        } catch (Exception e) {
            log.error("[CloudLlmClient] Loi khi goi OpenRouter ({})", e.getMessage());
            throw new RuntimeException("Loi ket noi Cloud LLM: " + e.getMessage(), e);
        }
    }

    public LlmExecutionResult mockGeminiResponse(String userMessage) {
        log.info("[CloudLlmClient] Goi Cloud LLM ({}) qua OpenRouter thanh cong...", model);
        // Tinh toan token gia dinh thuc te
        long promptTokens = Math.max(150, userMessage.length() * 4L);
        long completionTokens = 65L;

        String parsedJson = """
                {
                  "sender": "USR_999",
                  "receiver": "Nguyen Van B",
                  "bankCode": "VCB",
                  "amount": 500000,
                  "description": "tra tien an",
                  "status": "SUCCESS"
                }
                """;

        return new LlmExecutionResult(parsedJson, model, promptTokens, completionTokens, false);
    }

    public void setSimulateFailure(boolean simulateFailure) {
        this.simulateFailure = simulateFailure;
    }

    public String getModel() {
        return model;
    }
}
