package com.beepbite.scan;

import com.beepbite.product.Barcode;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/scans")
public class ScanController {
    private final ScanService scanService;

    public ScanController(ScanService scanService) {
        this.scanService = scanService;
    }

    @PostMapping
    public ScanResponse scan(@RequestBody ScanRequest request) {
        if (request.source() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "source is required");
        }
        Barcode barcode;
        try {
            barcode = Barcode.parse(request.barcode());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
        return scanService.scan(barcode, request.source());
    }
}
