package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.cost;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public record TraceMetadata(
        String department,
        String environment,
        String userId,
        String sessionId,
        String model,
        BigDecimal estimatedCost
) {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("department", department != null ? department : "UNKNOWN");
        map.put("environment", environment != null ? environment : "development");
        map.put("userId", userId != null ? userId : "ANONYMOUS");
        map.put("sessionId", sessionId != null ? sessionId : "N/A");
        map.put("model", model != null ? model : "gemini-2.5-flash");
        map.put("estimatedCost", estimatedCost != null ? estimatedCost.toPlainString() : "0.00000000");
        return map;
    }

    public String toJsonString() {
        try {
            return OBJECT_MAPPER.writeValueAsString(toMap());
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }
}
