package kz.aitusa.winterball.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import kz.aitusa.winterball.dto.ScannerDtos.*;
import kz.aitusa.winterball.security.TelegramAuthInterceptor;
import kz.aitusa.winterball.security.TelegramUser;
import kz.aitusa.winterball.service.ScannerService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/scanner")
public class ScannerController {

    private final ScannerService scannerService;

    public ScannerController(ScannerService scannerService) {
        this.scannerService = scannerService;
    }

    @GetMapping("/stats")
    public ScannerStatsResponse stats(HttpServletRequest request) {
        return scannerService.stats(currentUser(request));
    }

    @GetMapping("/registrations/{qrToken}")
    public ParticipantInfo lookup(HttpServletRequest request, @PathVariable String qrToken) {
        return scannerService.lookupByQr(currentUser(request), qrToken);
    }

    @PostMapping("/registrations/{qrToken}/check-in")
    public CheckInResponse checkIn(HttpServletRequest request, @PathVariable String qrToken) {
        return scannerService.checkIn(currentUser(request), qrToken);
    }

    @GetMapping("/bans")
    public List<BanEntry> listBans(HttpServletRequest request) {
        return scannerService.listBans(currentUser(request));
    }

    @PostMapping("/bans")
    public BanEntry addBan(HttpServletRequest request, @Valid @RequestBody AddBanRequest body) {
        return scannerService.addBan(currentUser(request), body);
    }

    @DeleteMapping("/bans/{id}")
    public ResponseEntity<Void> removeBan(HttpServletRequest request, @PathVariable Long id) {
        scannerService.removeBan(currentUser(request), id);
        return ResponseEntity.noContent().build();
    }

    private static TelegramUser currentUser(HttpServletRequest request) {
        return (TelegramUser) request.getAttribute(TelegramAuthInterceptor.TG_USER_ATTR);
    }
}
