package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.dto;

import java.math.BigDecimal;

public record TransactionDetails(
        String sender,
        String receiver,
        String bankCode,
        BigDecimal amount,
        String description,
        String status
) {}
