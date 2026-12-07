package com.beepbite.scan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beepbite.product.Barcode;
import com.beepbite.product.BaseUnit;
import com.beepbite.product.Product;
import com.beepbite.product.ProductLookupResult;
import com.beepbite.product.ProductLookupService;
import com.google.zxing.BarcodeFormat;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.util.unit.DataSize;

@WebMvcTest(ScanController.class)
@Import({ScanService.class, BarcodePhotoDecoder.class})
class ScanControllerTests {
    private static final Barcode BARCODE = Barcode.parse("4006381333931");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductLookupService productLookupService;

    @Test
    void answersKnownForAProductInTheLocalDatabase() throws Exception {
        when(productLookupService.lookup(BARCODE)).thenReturn(new ProductLookupResult.Found(oatDrink(), false));

        scan("{\"barcode\":\"4006381333931\",\"source\":\"MANUAL\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("KNOWN"))
                .andExpect(jsonPath("$.barcode").value("4006381333931"))
                .andExpect(jsonPath("$.product.name").value("Oat drink"))
                .andExpect(jsonPath("$.product.baseUnit").value("MILLILITER"))
                .andExpect(jsonPath("$.product.caloriesPer100").value(46.5))
                .andExpect(jsonPath("$.product.saltPer100").value(0.1));
    }

    @Test
    void answersNewForAProductAProviderJustFound() throws Exception {
        when(productLookupService.lookup(BARCODE)).thenReturn(new ProductLookupResult.Found(oatDrink(), true));

        scan("{\"barcode\":\"4006381333931\",\"source\":\"PHOTO\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("NEW"))
                .andExpect(jsonPath("$.product.name").value("Oat drink"));
    }

    @Test
    void answersNotFoundWithoutAProduct() throws Exception {
        when(productLookupService.lookup(BARCODE)).thenReturn(new ProductLookupResult.NotFound());

        scan("{\"barcode\":\"4006381333931\",\"source\":\"USB\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("NOT_FOUND"))
                .andExpect(jsonPath("$.barcode").value("4006381333931"))
                .andExpect(jsonPath("$.product").doesNotExist());
    }

    @Test
    void answersErrorWhenEveryProviderFailed() throws Exception {
        when(productLookupService.lookup(BARCODE)).thenReturn(new ProductLookupResult.Error());

        scan("{\"barcode\":\"4006381333931\",\"source\":\"CAMERA\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.product").doesNotExist());
    }

    @Test
    void normalizesUpcABeforeTheLookup() throws Exception {
        Barcode upcA = Barcode.parse("0036000291452");
        when(productLookupService.lookup(upcA)).thenReturn(new ProductLookupResult.NotFound());

        scan("{\"barcode\":\"036000291452\",\"source\":\"MANUAL\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.barcode").value("0036000291452"));
    }

    @Test
    void rejectsAnInvalidCheckDigit() throws Exception {
        scan("{\"barcode\":\"4006381333932\",\"source\":\"MANUAL\"}").andExpect(status().isBadRequest());
        verify(productLookupService, never()).lookup(any());
    }

    @Test
    void rejectsAMissingBarcode() throws Exception {
        scan("{\"source\":\"MANUAL\"}").andExpect(status().isBadRequest());
        verify(productLookupService, never()).lookup(any());
    }

    @Test
    void rejectsAMissingSource() throws Exception {
        scan("{\"barcode\":\"4006381333931\"}").andExpect(status().isBadRequest());
        verify(productLookupService, never()).lookup(any());
    }

    @Test
    void rejectsAnUnknownSource() throws Exception {
        scan("{\"barcode\":\"4006381333931\",\"source\":\"FAX\"}").andExpect(status().isBadRequest());
        verify(productLookupService, never()).lookup(any());
    }

    @Test
    void photoWithABarcodeRunsTheSameScanWithSourcePhoto() throws Exception {
        when(productLookupService.lookup(BARCODE)).thenReturn(new ProductLookupResult.Found(oatDrink(), false));
        byte[] photo = SampleBarcodeImages.jpeg(SampleBarcodeImages.photo(1600, 1200,
                SampleBarcodeImages.barcode("4006381333931", BarcodeFormat.EAN_13, 600), false));

        scanPhoto(photo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("KNOWN"))
                .andExpect(jsonPath("$.barcode").value("4006381333931"))
                .andExpect(jsonPath("$.product.name").value("Oat drink"));
        verify(productLookupService).lookup(BARCODE);
    }

    @Test
    void photoWithoutABarcodeAnswersNoBarcode() throws Exception {
        scanPhoto(SampleBarcodeImages.png(SampleBarcodeImages.blank(800, 600)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("NO_BARCODE"))
                .andExpect(jsonPath("$.barcode").doesNotExist())
                .andExpect(jsonPath("$.product").doesNotExist());
        verify(productLookupService, never()).lookup(any());
    }

    @Test
    void rejectsAnUploadThatIsNotAnImage() throws Exception {
        scanPhoto("hello".getBytes(StandardCharsets.US_ASCII)).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAnEmptyUpload() throws Exception {
        scanPhoto(new byte[0]).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAPhotoAboveTheSizeLimit() throws Exception {
        byte[] tooLarge = new byte[(int) DataSize.ofMegabytes(10).toBytes() + 1];

        scanPhoto(tooLarge).andExpect(status().isPayloadTooLarge());
        verify(productLookupService, never()).lookup(any());
    }

    private ResultActions scanPhoto(byte[] content) throws Exception {
        MockMultipartFile file = new MockMultipartFile("photo", "photo.jpg", "image/jpeg", content);
        return mockMvc.perform(multipart("/api/scans/photo").file(file));
    }

    private ResultActions scan(String body) throws Exception {
        return mockMvc.perform(post("/api/scans").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static Product oatDrink() {
        Product product = new Product("Oat drink", "OPENFOODFACTS", BaseUnit.MILLILITER);
        product.setBarcode(BARCODE);
        product.setCaloriesPer100(new BigDecimal("46.5"));
        product.setSaltPer100(new BigDecimal("0.1"));
        return product;
    }
}
