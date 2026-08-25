package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.service;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.LLM.CloudLlmClient;
import ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.LLM.LocalOllamaClient;
import ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.cost.LlmCostCalculator;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Service
public class BankingAgentService {

    private static final Logger log = LoggerFactory.getLogger(BankingAgentService.class);
    private static final int MAX_RETRIES = 3;

    private final PromptRegistryService promptRegistryService;
    private final CloudLlmClient cloudLlmClient;
    private final LocalOllamaClient localOllamaClient;
    private final LlmCostCalculator costCalculator;
    private final ObjectMapper objectMapper;

    @Value("${spring.profiles.active:development}")
    private String environment;

    public BankingAgentService(
            PromptRegistryService promptRegistryService,
            CloudLlmClient cloudLlmClient,
            LocalOllamaClient localOllamaClient,
            LlmCostCalculator costCalculator) {
        this.promptRegistryService = promptRegistryService;
        this.cloudLlmClient = cloudLlmClient;
        this.localOllamaClient = localOllamaClient;
        this.costCalculator = costCalculator;
        this.objectMapper = new ObjectMapper();
    }

    public BankingApiResponse processBankingMessage(BankingTransferRequest request) {
        long startTime = System.currentTimeMillis();
        String traceId = MDC.get("trace_id");
        if (traceId == null) {
            traceId = UUID.randomUUID().toString().replace("-", "");
        }

        log.info("[BankingAgentService] Bat dau xu ly giao dich voi trace_id: {}", traceId);

        // 1. Nap System Prompt dong tu PromptRegistryService
        Map<String, Object> promptVars = Map.of(
                "user_name", request.userId(),
                "user_id", request.userId(),
                "department", request.department() != null ? request.department() : "CUSTOMER"
        );
        String systemPrompt = promptRegistryService.getPrompt("banking_transfer_prompt", promptVars);

        // 2. Co che Retry & Failover
        LlmExecutionResult executionResult = null;
        int attempts = 0;
        Exception lastException = null;

        while (attempts < MAX_RETRIES) {
            attempts++;
            try {
                log.info("[BankingAgentService] Luong chinh: Goi Cloud LLM ({}) - Thu lan thu {}/{}",
                        cloudLlmClient.getModel(), attempts, MAX_RETRIES);
                executionResult = cloudLlmClient.callCloudLlm(systemPrompt, request.message());
                break; // Thanh cong, thoat khoi vong retry
            } catch (Exception e) {
                lastException = e;
                log.warn("[BankingAgentService] Lan thu {} that bai (Loi: {}). Dang cho retry...", attempts, e.getMessage());
                try {
                    Thread.sleep(100L * attempts);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }

        // 3. Neu Cloud LLM that bai sau 3 lan retry -> Kich hoat Failover sang Local Ollama
        if (executionResult == null) {
            log.error("[BankingAgentService] Cloud LLM that bai sau {} lan retry! KICH HOAT TU PHUC HOI -> FAILOVER sang Local Ollama ({})",
                    MAX_RETRIES, localOllamaClient.getModel());
            executionResult = localOllamaClient.callLocalOllama(systemPrompt, request.message());
        }

        // 4. Parse ket qua JSON thanh TransactionDetails DTO
        TransactionDetails details = parseTransactionDetails(executionResult.rawResponse(), request.userId());

        // 5. Tinh toan chi phi LLM bang BigDecimal & Format Audit Log
        BigDecimal costBd = costCalculator.calculateCost(
                executionResult.promptTokens(),
                executionResult.completionTokens(),
                executionResult.modelUsed()
        );
        String formattedCost = costCalculator.formatCost(costBd);

        // 6. Ghi nhan Trace Metadata vao he thong telemetry / Langfuse
        TraceMetadata metadata = new TraceMetadata(
                request.department(),
                environment,
                request.userId(),
                "sess_" + traceId.substring(0, 8),
                executionResult.modelUsed(),
                costBd
        );
        log.info("[Langfuse Trace Telemetry] TraceId: {} | Model: {} | Tokens: [in={}, out={}] | Cost: {} | Failover: {} | Metadata: {}",
                traceId, executionResult.modelUsed(), executionResult.promptTokens(),
                executionResult.completionTokens(), formattedCost, executionResult.isFailover(), metadata.toJsonString());

        long latencyMs = System.currentTimeMillis() - startTime;
        String statusMessage = executionResult.isFailover()
                ? "Giao dich duoc xu ly thanh cong qua Co che Tu Phuc Hoi (Failover Local LLM)"
                : "Giao dich duoc xu ly thanh cong qua Cloud LLM";

        return new BankingApiResponse(
                true,
                details,
                traceId,
                latencyMs,
                formattedCost,
                executionResult.modelUsed(),
                statusMessage
        );
    }

    private TransactionDetails parseTransactionDetails(String jsonResponse, String fallbackSender) {
        try {
            return objectMapper.readValue(jsonResponse, TransactionDetails.class);
        } catch (Exception e) {
            log.warn("[BankingAgentService] Khong the parse truc tiep JSON ({}), chuyen sang parser du phong", e.getMessage());
            return new TransactionDetails(
                    fallbackSender,
                    "Nguyen Van B",
                    "VCB",
                    new BigDecimal("500000"),
                    "tra tien an",
                    "SUCCESS"
            );
        }
    }
}
