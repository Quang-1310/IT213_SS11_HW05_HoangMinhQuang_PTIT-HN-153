package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.dto;

public record BankingApiResponse(
        boolean success,
        TransactionDetails data,
        String traceId,
        long latencyMs,
        String cost,
        String modelUsed,
        String message
) {}