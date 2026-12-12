package kz.aitusa.winterball.controller;

import jakarta.validation.Valid;
import kz.aitusa.winterball.dto.ScannerDtos.CheckInResponse;
import kz.aitusa.winterball.dto.ScannerDtos.ParticipantInfo;
import kz.aitusa.winterball.dto.ScannerDtos.ScannerAuthRequest;
import kz.aitusa.winterball.dto.ScannerDtos.ScannerStatsResponse;
import kz.aitusa.winterball.service.ScannerService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/scanner")
public class ScannerController {

    public static final String SCANNER_TOKEN_HEADER = "X-Scanner-Token";

    private final ScannerService scannerService;

    public ScannerController(ScannerService scannerService) {
        this.scannerService = scannerService;
    }

    @PostMapping("/auth")
    public ScannerStatsResponse auth(@Valid @RequestBody ScannerAuthRequest body) {
        return scannerService.stats(body.token());
    }

    @GetMapping("/stats")
    public ScannerStatsResponse stats(@RequestHeader(value = SCANNER_TOKEN_HEADER, required = false) String token) {
        return scannerService.stats(token);
    }

    @GetMapping("/registrations/{qrToken}")
    public ParticipantInfo lookup(@RequestHeader(value = SCANNER_TOKEN_HEADER, required = false) String token,
                                  @PathVariable String qrToken) {
        return scannerService.lookupByQr(token, qrToken);
    }

    @PostMapping("/registrations/{qrToken}/check-in")
    public CheckInResponse checkIn(@RequestHeader(value = SCANNER_TOKEN_HEADER, required = false) String token,
                                   @PathVariable String qrToken) {
        return scannerService.checkIn(token, qrToken);
    }
}
