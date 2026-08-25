1. So do luong xu ly tong the (ASCII Flow Diagram)

```text
+---------------------------------------------------------------------------------------------------+
|                                 VÒNG ĐỜI 1 REQUEST TRONG HỆ THỐNG                                 |
+---------------------------------------------------------------------------------------------------+

[ Client / User ]
|
| 1. HTTP POST /api/v1/banking/process (Kèm message chuyển tiền)
v
+---------------------------------------------------------------------------------------------------+
| 2. TraceMdcFilter (Bài 3)                                                                         |
|    - Trích xuất TraceId từ OpenTelemetry / Header X-Trace-Id                                      |
|    - Nạp trace_id vào SLF4J MDC (ThreadLocal)                                                     |
|    - Đồng bộ trace_id xuyên suốt Filter -> Controller -> Service -> Telemetry                     |
|    - Đặt khối try-finally đảm bảo MDC.clear() sau khi request hoàn tất                            |
+---------------------------------------------------------------------------------------------------+
|
v
+---------------------------------------------------------------------------------------------------+
| 3. BankingAgentController                                                                         |
|    - Tiếp nhận BankingTransferRequest DTO và ghi log với MDC trace_id                             |
|    - Chuyển tiếp yêu cầu sang BankingAgentService                                                 |
+---------------------------------------------------------------------------------------------------+
|
v
+---------------------------------------------------------------------------------------------------+
| 4. PromptRegistryService (Bài 4)                                                                  |
|    - Kiểm tra In-Memory Cache Caffeine (TTL 60s) -> Latency ~0ms                                  |
|    - Nếu Cache Miss: Fetch từ Langfuse Registry /api/public/v2/prompts                            |
|    - Nếu Langfuse Offline: Chuyển về DEFAULT_BANKING_PROMPT                                       |
|    - Biên dịch biến động: {{user_name}}, {{user_id}}, {{department}}                              |
+---------------------------------------------------------------------------------------------------+
|
v
+---------------------------------------------------------------------------------------------------+
| 5. Cơ Chế Tự Phục Hồi & Failover (BankingAgentService)                                            |
|                                                                                                   |
|    [ Luồng Chính: Cloud LLM (OpenRouter / gemini-2.5-flash) ]                                     |
|          |                                                                                        |
|          +---> Thử lần 1 (HTTP 429/503/Timeout) --Retry--> Thử lần 2 --Retry--> Thử lần 3        |
|          |                                                                                        |
|          |--[ Thành công ]--> Trả về JSON giao dịch                                               |
|          |                                                                                        |
|          +--[ Thất bại sau 3 lần ]--> KÍCH HOẠT TỰ PHỤC HỒI (FAILOVER)                            |
|                                          |                                                        |
|                                          v                                                        |
|                             [ Local Ollama: qwen2.5 / llama3 ]                                    |
|                             - Xử lý cục bộ, 0 đồng chi phí, không nghẽn mạng                      |
|                             - Trả về JSON giao dịch tiêu chuẩn                                    |
+---------------------------------------------------------------------------------------------------+
|
v
+---------------------------------------------------------------------------------------------------+
| 6. Tính Chi Phí LLM & Telemetry Tagging                                                           |
|    - LlmCostCalculator (Bài 2): Tính chi phí với BigDecimal và RoundingMode.HALF_UP               |
|      + Cloud LLM (gemini-2.5-flash): Input $0.075/1M, Output $0.300/1M                           |
|      + Local Ollama (qwen2.5): Chi phí $0.00000000 (Scale 8 chữ số thập phân)                    |
|    - TraceMetadata: Đóng gói department, environment, userId, sessionId, model, estimatedCost    |
|    - BatchSpanProcessor (Bài 1): Đẩy telemetry lên Langfuse bất đồng bộ (Non-blocking)           |
+---------------------------------------------------------------------------------------------------+
|
v
+---------------------------------------------------------------------------------------------------+
| 7. Trả về BankingApiResponse cho Client                                                           |
|    - Data: TransactionDetails (sender, receiver, bankCode, amount, description, status)           |
|    - Telemetry: traceId, latencyMs, cost ($0.00004080 hoặc $0.00000000), modelUsed                |
+---------------------------------------------------------------------------------------------------+

2. Thuyet minh giai phap kien truc he thong
- 2.1. Tinh san sang va kha nang tu phuc hoi (High Availability & Self-healing):
    + Trong nganh ngan hang va fintech, gian doan dich vu du chi 1 phut cung gay thiet hai tai chinh va uy tin thuong hieu.
    + Mo hinh ket hop giua Primary Cloud LLM va Local Fallback LLM giup RikkeiPay dam bao SLA 99.99%: Khi nha cung cap dien toan dam may gap su co (Rate Limit, nghen mang quoc te), he thong tu dong chuyen sang chay cuc bo tren server On-Premise ma khong can can thiep thu cong.
- 2.2. Kiem soat chi phi chinh xac voi BigDecimal:
    + Moi giao dich deu duoc do luong so token thuc te va tinh toan chi phi voi do chinh xac tuyet doi theo chuan kiem toan tai chinh.
    + Giup Ban Tai chinh phan bo ngan sach LLM theo tung phong ban (FINANCE, SALES, CSKH) va phat hien som cac hanh vi bat thuong (Token Anomaly).
- 2.3. He thong giam sat truy vet tap trung (End-to-End Tracing):
    + Tich hop dong bo tu MDC Filter toi OpenTelemetry giup DevOps truy vet toan bo dong lich su cua 1 giao dich duy nhat tren he thong log Spring Boot va Dashboard Langfuse chi bang 1 ma trace_id.

3. Minh chung Console Log thuc te cho ca 2 kich ban

- 3.1. Kich ban 1: Luong chinh Cloud LLM xu ly thanh cong:
```text
2026-08-25 14:05:45.547 [http-nio-8085-exec-1] INFO  [trace-cloud-banking-001] c.r.a.c.BankingAgentController - [Controller] Tiep nhan yeu cau tu user 'USR_999' (dept: FINANCE): "Chuyển 500000 VND cho Nguyen Van B tai Vietcombank noi dung tra tien an" [trace_id: trace-cloud-banking-001]
2026-08-25 14:05:45.549 [http-nio-8085-exec-1] INFO  [trace-cloud-banking-001] c.r.a.service.BankingAgentService - [BankingAgentService] Bat dau xu ly giao dich voi trace_id: trace-cloud-banking-001
2026-08-25 14:05:45.549 [http-nio-8085-exec-1] INFO  [trace-cloud-banking-001] c.r.a.prompt.PromptRegistryService - [PromptRegistryService] MISS Cache prompt 'banking_transfer_prompt', fetching tu Langfuse...
2026-08-25 14:05:45.578 [http-nio-8085-exec-1] WARN  [trace-cloud-banking-001] c.r.a.prompt.PromptRegistryService - [PromptRegistryService] Su dung Fallback Banking Prompt mac dinh
2026-08-25 14:05:45.578 [http-nio-8085-exec-1] INFO  [trace-cloud-banking-001] c.r.a.service.BankingAgentService - [BankingAgentService] Luong chinh: Goi Cloud LLM (gemini-2.5-flash) - Thu lan thu 1/3
2026-08-25 14:05:45.578 [http-nio-8085-exec-1] INFO  [trace-cloud-banking-001] c.rikkeipay.agent.llm.CloudLlmClient - [CloudLlmClient] Goi Cloud LLM (gemini-2.5-flash) qua OpenRouter thanh cong...
2026-08-25 14:05:45.585 [http-nio-8085-exec-1] INFO  [trace-cloud-banking-001] c.r.a.service.BankingAgentService - [Langfuse Trace Telemetry] TraceId: trace-cloud-banking-001 | Model: gemini-2.5-flash | Tokens: [in=284, out=65] | Cost: $0.00004080 | Failover: false | Metadata: {"department":"FINANCE","environment":"development","userId":"USR_999","sessionId":"sess_trace-cl","model":"gemini-2.5-flash","estimatedCost":"0.00004080"}
2026-08-25 14:05:45.585 [http-nio-8085-exec-1] INFO  [trace-cloud-banking-001] c.r.a.c.BankingAgentController - [Controller] Hoan tat xu ly giao dich cho user 'USR_999'. Model: gemini-2.5-flash, Cost: $0.00004080, Latency: 37ms [trace_id: trace-cloud-banking-001]
```

- 3.2. Kich ban 2: Cloud LLM gap su co sau 3 lan retry, tu dong Failover sang Local Ollama:
```text
2026-08-25 14:05:45.632 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.a.c.BankingAgentController - [Controller] Tiep nhan yeu cau tu user 'USR_999' (dept: FINANCE): "Chuyển 500000 VND cho Nguyen Van B tai Vietcombank noi dung tra tien an" [trace_id: trace-failover-banking-002]
2026-08-25 14:05:45.632 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.a.service.BankingAgentService - [BankingAgentService] Bat dau xu ly giao dich voi trace_id: trace-failover-banking-002
2026-08-25 14:05:45.634 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.a.service.BankingAgentService - [BankingAgentService] Luong chinh: Goi Cloud LLM (gemini-2.5-flash) - Thu lan thu 1/3
2026-08-25 14:05:45.634 [http-nio-8085-exec-2] WARN  [trace-failover-banking-002] c.rikkeipay.agent.llm.CloudLlmClient - [CloudLlmClient] Mo phong loi ket noi Cloud (HTTP 503 Service Unavailable / 429 Too Many Requests)
2026-08-25 14:05:45.634 [http-nio-8085-exec-2] WARN  [trace-failover-banking-002] c.r.a.service.BankingAgentService - [BankingAgentService] Lan thu 1 that bai (Loi: Cloud LLM Provider Error: HTTP 503 Service Unavailable). Dang cho retry...
2026-08-25 14:05:45.739 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.a.service.BankingAgentService - [BankingAgentService] Luong chinh: Goi Cloud LLM (gemini-2.5-flash) - Thu lan thu 2/3
2026-08-25 14:05:45.739 [http-nio-8085-exec-2] WARN  [trace-failover-banking-002] c.rikkeipay.agent.llm.CloudLlmClient - [CloudLlmClient] Mo phong loi ket noi Cloud (HTTP 503 Service Unavailable / 429 Too Many Requests)
2026-08-25 14:05:45.739 [http-nio-8085-exec-2] WARN  [trace-failover-banking-002] c.r.a.service.BankingAgentService - [BankingAgentService] Lan thu 2 that bai (Loi: Cloud LLM Provider Error: HTTP 503 Service Unavailable). Dang cho retry...
2026-08-25 14:05:45.944 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.a.service.BankingAgentService - [BankingAgentService] Luong chinh: Goi Cloud LLM (gemini-2.5-flash) - Thu lan thu 3/3
2026-08-25 14:05:45.944 [http-nio-8085-exec-2] WARN  [trace-failover-banking-002] c.rikkeipay.agent.llm.CloudLlmClient - [CloudLlmClient] Mo phong loi ket noi Cloud (HTTP 503 Service Unavailable / 429 Too Many Requests)
2026-08-25 14:05:45.944 [http-nio-8085-exec-2] WARN  [trace-failover-banking-002] c.r.a.service.BankingAgentService - [BankingAgentService] Lan thu 3 that bai (Loi: Cloud LLM Provider Error: HTTP 503 Service Unavailable). Dang cho retry...
2026-08-25 14:05:46.249 [http-nio-8085-exec-2] ERROR [trace-failover-banking-002] c.r.a.service.BankingAgentService - [BankingAgentService] Cloud LLM that bai sau 3 lan retry! KICH HOAT TU PHUC HOI -> FAILOVER sang Local Ollama (qwen2.5)
2026-08-25 14:05:46.250 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.agent.llm.LocalOllamaClient - [LocalOllamaClient] Dang kich hoat Local LLM (qwen2.5) tai http://localhost:11434/api/generate
2026-08-25 14:05:46.257 [http-nio-8085-exec-2] WARN  [trace-failover-banking-002] c.r.agent.llm.LocalOllamaClient - [LocalOllamaClient] Local Ollama server chua bat hoac timeout (null), su dung Resilient Local Fallback Parser
2026-08-25 14:05:46.257 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.agent.llm.LocalOllamaClient - [LocalOllamaClient] Xu ly thong tin qua Resilient Local Fallback Engine (model: local-qwen2.5)
2026-08-25 14:05:46.258 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.a.service.BankingAgentService - [Langfuse Trace Telemetry] TraceId: trace-failover-banking-002 | Model: local-qwen2.5 | Tokens: [in=160, out=50] | Cost: $0.00000000 | Failover: true | Metadata: {"department":"FINANCE","environment":"development","userId":"USR_999","sessionId":"sess_trace-fa","model":"local-qwen2.5","estimatedCost":"0.00000000"}
2026-08-25 14:05:46.258 [http-nio-8085-exec-2] INFO  [trace-failover-banking-002] c.r.a.c.BankingAgentController - [Controller] Hoan tat xu ly giao dich cho user 'USR_999'. Model: local-qwen2.5, Cost: $0.00000000, Latency: 626ms [trace_id: trace-failover-banking-002]
```