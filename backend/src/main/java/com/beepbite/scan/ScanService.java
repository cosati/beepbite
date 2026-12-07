package com.beepbite.scan;

import com.beepbite.product.Barcode;
import com.beepbite.product.ProductLookupResult;
import com.beepbite.product.ProductLookupService;
import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** The scan logic shared by every input path (typed code, photo, and later USB and camera). */
@Service
public class ScanService {
    private static final Logger logger = LoggerFactory.getLogger(ScanService.class);

    private final ProductLookupService productLookupService;
    private final BarcodePhotoDecoder photoDecoder;

    public ScanService(ProductLookupService productLookupService, BarcodePhotoDecoder photoDecoder) {
        this.productLookupService = productLookupService;
        this.photoDecoder = photoDecoder;
    }

    /**
     * Decodes the barcode in a photo and scans it with source {@code PHOTO}.
     *
     * @throws BarcodePhotoDecoder.UnreadableImageException if the upload is not a readable image
     */
    public ScanResponse scanPhoto(InputStream photo) throws IOException {
        Optional<Barcode> barcode = photoDecoder.decode(photo);
        if (barcode.isEmpty()) {
            logger.info("Scan from {}: {}", ScanSource.PHOTO, ScanResult.NO_BARCODE);
            return ScanResponse.withoutProduct(ScanResult.NO_BARCODE, null);
        }
        return scan(barcode.get(), ScanSource.PHOTO);
    }

    public ScanResponse scan(Barcode barcode, ScanSource source) {
        ProductLookupResult lookupResult = productLookupService.lookup(barcode);
        ScanResponse response = switch (lookupResult) {
            case ProductLookupResult.Found found -> ScanResponse.withProduct(
                    found.newlyFetched() ? ScanResult.NEW : ScanResult.KNOWN, found.product());
            case ProductLookupResult.NotFound notFound ->
                    ScanResponse.withoutProduct(ScanResult.NOT_FOUND, barcode.value());
            case ProductLookupResult.Error error -> ScanResponse.withoutProduct(ScanResult.ERROR, barcode.value());
        };
        logger.info("Scan of {} from {}: {}", barcode.value(), source, response.result());
        return response;
    }
}
