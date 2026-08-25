package ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.dto.BankingApiResponse;
import ra.edu.it213_ss11_hw05_hoangminhquang_ptithn153.dto.BankingTransferRequest;

@RestController
@RequestMapping("/api/v1/banking")
public class BankingAgentController {

    private static final Logger log = LoggerFactory.getLogger(BankingAgentController.class);
    private final BankingAgentService bankingAgentService;

    public BankingAgentController(BankingAgentService bankingAgentService) {
        this.bankingAgentService = bankingAgentService;
    }

    @PostMapping("/process")
    public ResponseEntity<BankingApiResponse> processTransferMessage(@RequestBody BankingTransferRequest request) {
        log.info("[Controller] Tiep nhan yeu cau tu user '{}' (dept: {}): \"{}\" [trace_id: {}]",
                request.userId(), request.department(), request.message(), MDC.get("trace_id"));

        BankingApiResponse response = bankingAgentService.processBankingMessage(request);

        log.info("[Controller] Hoan tat xu ly giao dich cho user '{}'. Model: {}, Cost: {}, Latency: {}ms [trace_id: {}]",
                request.userId(), response.modelUsed(), response.cost(), response.latencyMs(), MDC.get("trace_id"));

        return ResponseEntity.ok(response);
    }
}