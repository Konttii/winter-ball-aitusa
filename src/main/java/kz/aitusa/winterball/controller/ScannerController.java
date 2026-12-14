package kz.aitusa.winterball.controller;

import jakarta.validation.Valid;
import kz.aitusa.winterball.dto.ScannerDtos.*;
import kz.aitusa.winterball.service.ScannerService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @GetMapping("/bans")
    public List<BanEntry> listBans(@RequestHeader(value = SCANNER_TOKEN_HEADER, required = false) String token) {
        return scannerService.listBans(token);
    }

    @PostMapping("/bans")
    public BanEntry addBan(@RequestHeader(value = SCANNER_TOKEN_HEADER, required = false) String token,
                           @Valid @RequestBody AddBanRequest body) {
        return scannerService.addBan(token, body);
    }

    @DeleteMapping("/bans/{id}")
    public ResponseEntity<Void> removeBan(@RequestHeader(value = SCANNER_TOKEN_HEADER, required = false) String token,
                                          @PathVariable Long id) {
        scannerService.removeBan(token, id);
        return ResponseEntity.noContent().build();
    }
}
