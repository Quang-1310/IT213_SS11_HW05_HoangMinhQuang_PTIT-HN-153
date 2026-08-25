package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.client;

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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Optional;

@Component
public class LangfuseClient {

    private static final Logger log = LoggerFactory.getLogger(LangfuseClient.class);
    private final String host;
    private final String basicAuthHeader;
    private final Duration timeout;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public LangfuseClient(
            @Value("${langfuse.host:http://localhost:3000}") String host,
            @Value("${langfuse.public-key:pk-lf-rikkeipay_dev_publickey}") String publicKey,
            @Value("${langfuse.secret-key:sk-lf-rikkeipay_dev_secretkey}") String secretKey) {
        this.host = host != null ? host.replaceAll("/+$", "") : "http://localhost:3000";
        String credentials = (publicKey != null ? publicKey : "") + ":" + (secretKey != null ? secretKey : "");
        this.basicAuthHeader = "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        this.timeout = Duration.ofSeconds(2);
        this.httpClient = HttpClient.newBuilder().connectTimeout(this.timeout).build();
        this.objectMapper = new ObjectMapper();
    }

    public Optional<String> fetchPromptFromRegistry(String promptName) {
        String url = String.format("%s/api/public/v2/prompts/%s?label=production", host, promptName);
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Authorization", basicAuthHeader)
                    .header("Accept", "application/json")
                    .timeout(timeout)
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                JsonNode root = objectMapper.readTree(response.body());
                if (root.has("prompt")) return Optional.of(root.get("prompt").asText());
                if (root.has("template")) return Optional.of(root.get("template").asText());
                return Optional.of(response.body());
            }
            return Optional.empty();
        } catch (Exception e) {
            log.warn("[LangfuseClient] Langfuse offline hoac loi mang: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
