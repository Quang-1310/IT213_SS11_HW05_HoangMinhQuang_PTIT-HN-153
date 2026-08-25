package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.dto;

public record LlmExecutionResult(
        String rawResponse,
        String modelUsed,
        long promptTokens,
        long completionTokens,
        boolean isFailover
) {}
