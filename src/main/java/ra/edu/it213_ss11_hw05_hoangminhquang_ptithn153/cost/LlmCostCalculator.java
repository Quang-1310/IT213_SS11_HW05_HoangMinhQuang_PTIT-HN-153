package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.cost;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

@Component
public class LlmCostCalculator {

    private static final BigDecimal ONE_MILLION = new BigDecimal("1000000");
    private static final BigDecimal GEMINI_FLASH_INPUT_PRICE_PER_M = new BigDecimal("0.075");
    private static final BigDecimal GEMINI_FLASH_OUTPUT_PRICE_PER_M = new BigDecimal("0.300");
    private static final int CALCULATION_SCALE = 12;
    private static final int AUDIT_SCALE = 8;

    public BigDecimal calculateCost(long inputTokens, long outputTokens, String model) {
        if (inputTokens < 0 || outputTokens < 0) {
            throw new IllegalArgumentException("Tokens cannot be negative");
        }

        if (model != null && (model.toLowerCase().contains("qwen") || model.toLowerCase().contains("ollama") || model.toLowerCase().contains("llama"))) {
            // Local model has $0.00 cost
            return BigDecimal.ZERO.setScale(AUDIT_SCALE, RoundingMode.HALF_UP);
        }

        BigDecimal inputTokensBd = BigDecimal.valueOf(inputTokens);
        BigDecimal outputTokensBd = BigDecimal.valueOf(outputTokens);

        BigDecimal inputCost = inputTokensBd
                .multiply(GEMINI_FLASH_INPUT_PRICE_PER_M)
                .divide(ONE_MILLION, CALCULATION_SCALE, RoundingMode.HALF_UP);

        BigDecimal outputCost = outputTokensBd
                .multiply(GEMINI_FLASH_OUTPUT_PRICE_PER_M)
                .divide(ONE_MILLION, CALCULATION_SCALE, RoundingMode.HALF_UP);

        return inputCost.add(outputCost).setScale(AUDIT_SCALE, RoundingMode.HALF_UP);
    }

    public String formatCost(BigDecimal cost) {
        if (cost == null) {
            cost = BigDecimal.ZERO;
        }
        BigDecimal scaledCost = cost.setScale(AUDIT_SCALE, RoundingMode.HALF_UP);
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.US);
        DecimalFormat df = new DecimalFormat("$0.00000000", symbols);
        return df.format(scaledCost);
    }
}
