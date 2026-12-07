package com.beepbite.scan;

import com.beepbite.product.Barcode;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.unit.DataSize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/scans")
public class ScanController {
    private final ScanService scanService;
    private final DataSize photoMaxSize;

    public ScanController(
            ScanService scanService,
            @Value("${beepbite.scans.photo-max-size:10MB}") DataSize photoMaxSize) {
        this.scanService = scanService;
        this.photoMaxSize = photoMaxSize;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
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

    @PostMapping(path = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ScanResponse scanPhoto(@RequestParam("photo") MultipartFile photo) throws IOException {
        if (photo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "photo is empty");
        }
        // Spring's multipart limit enforces this on a real server. The check here keeps the
        // limit in one place and makes it testable.
        if (photo.getSize() > photoMaxSize.toBytes()) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "photo is larger than " + photoMaxSize.toMegabytes() + " MB");
        }
        try (InputStream input = photo.getInputStream()) {
            return scanService.scanPhoto(input);
        } catch (BarcodePhotoDecoder.UnreadableImageException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
    }
}
