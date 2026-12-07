package com.beepbite.scan;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beepbite.product.Barcode;
import com.beepbite.product.BaseUnit;
import com.beepbite.product.Product;
import com.beepbite.product.ProductLookupResult;
import com.beepbite.product.ProductLookupService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(ScanController.class)
@Import(ScanService.class)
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
