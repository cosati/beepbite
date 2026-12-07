package com.beepbite.consumption;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beepbite.common.BadRequestException;
import com.beepbite.common.NotFoundException;
import com.beepbite.product.BaseUnit;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ConsumptionController.class)
class ConsumptionControllerTests {
    private static final EntryResponse ENTRY = new EntryResponse(
            3L,
            Instant.parse("2026-12-07T07:00:00Z"),
            new EntryResponse.ProductSummary(1L, "Water", null, BaseUnit.MILLILITER),
            BigDecimal.ONE,
            new EntryResponse.UnitSummary(11L, "glass", new BigDecimal("250")),
            new BigDecimal("250.000"),
            null,
            new Nutrients(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    new BigDecimal("250.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ConsumptionService consumptionService;

    @Test
    void createsAnEntry() throws Exception {
        when(consumptionService.create(any())).thenReturn(ENTRY);

        mockMvc.perform(post("/api/entries").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":1,\"unitId\":11}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.consumedAt").value("2026-12-07T07:00:00Z"))
                .andExpect(jsonPath("$.unit.name").value("glass"))
                .andExpect(jsonPath("$.nutrients.water").value(250.0));
        verify(consumptionService).create(new EntryRequest(1L, null, null, 11L, null));
    }

    @Test
    void listsADay() throws Exception {
        when(consumptionService.listDay(LocalDate.of(2026, 12, 7))).thenReturn(List.of(ENTRY));

        mockMvc.perform(get("/api/entries").param("date", "2026-12-07"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].product.name").value("Water"));
    }

    @Test
    void listsTodayWithoutADate() throws Exception {
        when(consumptionService.listDay(null)).thenReturn(List.of());

        mockMvc.perform(get("/api/entries")).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void updatesAnEntry() throws Exception {
        when(consumptionService.update(eq(3L), any())).thenReturn(ENTRY);

        mockMvc.perform(put("/api/entries/3").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consumedAt\":\"2026-12-07T07:00:00Z\",\"quantity\":1,\"unitId\":11}"))
                .andExpect(status().isOk());
        verify(consumptionService).update(3L,
                new EntryRequest(null, Instant.parse("2026-12-07T07:00:00Z"), BigDecimal.ONE, 11L, null));
    }

    @Test
    void deletesAnEntry() throws Exception {
        mockMvc.perform(delete("/api/entries/3")).andExpect(status().isNoContent());
        verify(consumptionService).delete(3L);
    }

    @Test
    void mapsErrorsToStatusCodes() throws Exception {
        when(consumptionService.get(404L)).thenThrow(new NotFoundException("Entry 404 does not exist"));
        doThrow(new BadRequestException("quantity is required")).when(consumptionService).update(eq(3L), any());

        mockMvc.perform(get("/api/entries/404")).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/entries/3").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/entries").param("date", "yesterday")).andExpect(status().isBadRequest());
    }

    @Test
    void answersTheDefaultPortion() throws Exception {
        when(consumptionService.defaultPortion(1L))
                .thenReturn(new DefaultPortion(BigDecimal.ONE, 11L, "glass", new BigDecimal("250.000")));

        mockMvc.perform(get("/api/products/1/default-portion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unitName").value("glass"))
                .andExpect(jsonPath("$.amount").value(250.0));
    }
}
