package com.beepbite.summary;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beepbite.targets.Nutrient;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SummaryController.class)
class SummaryControllerTests {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SummaryService summaryService;

    @Test
    void answersTheDailySummary() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 7);
        when(summaryService.daily(day)).thenReturn(new DailySummary(day, "Europe/Warsaw", 2, List.of(
                new DailySummary.NutrientSummary(Nutrient.SALT, new BigDecimal("6.50"), null,
                        new BigDecimal("5.00"), TargetStatus.ABOVE_MAX, 0))));

        mockMvc.perform(get("/api/summary/daily").param("date", "2026-12-07"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-07"))
                .andExpect(jsonPath("$.timezone").value("Europe/Warsaw"))
                .andExpect(jsonPath("$.entryCount").value(2))
                .andExpect(jsonPath("$.nutrients[0].nutrient").value("SALT"))
                .andExpect(jsonPath("$.nutrients[0].consumed").value(6.5))
                .andExpect(jsonPath("$.nutrients[0].status").value("ABOVE_MAX"));
    }

    @Test
    void refusesAnInvalidDate() throws Exception {
        mockMvc.perform(get("/api/summary/daily").param("date", "today")).andExpect(status().isBadRequest());
    }
}
