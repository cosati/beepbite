package com.beepbite.product;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beepbite.common.ConflictException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProductController.class)
class ProductControllerTests {
    private static final ProductResponse WATER = new ProductResponse(
            1L, null, "Water", null, "BUILTIN", BaseUnit.MILLILITER,
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            null, false, false,
            List.of(new ProductResponse.Unit(11L, "glass", new BigDecimal("250")),
                    new ProductResponse.Unit(12L, "bottle", new BigDecimal("500"))));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProductService productService;

    @Test
    void createsAManualProduct() throws Exception {
        when(productService.createManual(any())).thenReturn(WATER);

        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Water\",\"baseUnit\":\"MILLILITER\","
                                + "\"units\":[{\"name\":\"glass\",\"amount\":250}]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void answersTheWaterProductWithItsUnits() throws Exception {
        when(productService.water()).thenReturn(WATER);

        mockMvc.perform(get("/api/products/water"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.units[0].name").value("glass"))
                .andExpect(jsonPath("$.units[1].amount").value(500));
    }

    @Test
    void answersConflictForADuplicateBarcode() throws Exception {
        when(productService.createManual(any())).thenThrow(new ConflictException("duplicate"));

        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Copy\",\"baseUnit\":\"GRAM\",\"barcode\":\"4006381333931\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void refusesAnUnknownBaseUnit() throws Exception {
        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Odd\",\"baseUnit\":\"PIECE\"}"))
                .andExpect(status().isBadRequest());
    }
}
