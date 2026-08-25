package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.langfuse.client.LangfuseClient;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class PromptRegistryService {

    private static final Logger log = LoggerFactory.getLogger(PromptRegistryService.class);

    public static final String DEFAULT_BANKING_PROMPT = """
            Ban la tro ly AI Ngan hang RikkeiPay chuyen xu ly giao dich chuyen khoan.
            Nguoi dung: {{user_name}} (Ma: {{user_id}}, Phong ban: {{department}})
            Yeu cau nghiep vu: Hay trich xuat cac truong sau tu tin nhan cua khach hang duoi dang JSON:
            {
              "sender": "{{user_id}}",
              "receiver": "<ten hoac so tai khoan nguoi nhan>",
              "bankCode": "<ma ngan hang nhu VCB, MB, TCB, CTG hoac mac dinh VCB>",
              "amount": <so tien kieu so>,
              "description": "<noi dung chuyen khoan>",
              "status": "SUCCESS"
            }
            Chi tra ve duy nhat chuoi JSON, khong kem loi dan giai thich nao khac.
            """;

    private final LangfuseClient langfuseClient;
    private final Cache<String, String> promptCache;

    public PromptRegistryService(
            LangfuseClient langfuseClient,
            @Value("${langfuse.cache.ttl-seconds:60}") long ttlSeconds,
            @Value("${langfuse.cache.max-size:500}") long maxSize) {
        this.langfuseClient = langfuseClient;
        this.promptCache = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofSeconds(ttlSeconds))
                .maximumSize(maxSize)
                .build();
    }

    public String getPrompt(String promptName, Map<String, Object> variables) {
        String template = promptCache.getIfPresent(promptName);
        if (template == null) {
            log.info("[PromptRegistryService] MISS Cache prompt '{}', fetching tu Langfuse...", promptName);
            try {
                Optional<String> remote = langfuseClient.fetchPromptFromRegistry(promptName);
                if (remote.isPresent()) {
                    template = remote.get();
                    promptCache.put(promptName, template);
                    log.info("[PromptRegistryService] Da luu prompt '{}' vao cache cuc bo", promptName);
                } else {
                    log.warn("[PromptRegistryService] Su dung Fallback Banking Prompt mac dinh");
                    template = DEFAULT_BANKING_PROMPT;
                }
            } catch (Exception e) {
                log.error("[PromptRegistryService] Loi lay prompt, chuyen ve Fallback Prompt: {}", e.getMessage());
                template = DEFAULT_BANKING_PROMPT;
            }
        } else {
            log.debug("[PromptRegistryService] HIT Cache cho prompt '{}'", promptName);
        }

        return compileVariables(template, variables);
    }

    private String compileVariables(String template, Map<String, Object> variables) {
        if (template == null) return "";
        if (variables == null || variables.isEmpty()) return template;

        String result = template;
        Pattern pattern = Pattern.compile("\\{\\{(\\s*\\w+\\s*)\\}\\}");
        Matcher matcher = pattern.matcher(template);

        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1).trim();
            Object val = variables.get(key);
            String rep = val != null ? Matcher.quoteReplacement(String.valueOf(val)) : matcher.group(0);
            matcher.appendReplacement(sb, rep);
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
}
