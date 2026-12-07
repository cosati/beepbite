package com.beepbite.targets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.beepbite.common.BadRequestException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TargetController.class)
class TargetControllerTests {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TargetService targetService;

    @Test
    void listsDailyTargets() throws Exception {
        when(targetService.listDaily()).thenReturn(List.of(
                new TargetResponse(Nutrient.PROTEIN, new BigDecimal("120.00"), null)));

        mockMvc.perform(get("/api/targets/daily"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nutrient").value("PROTEIN"))
                .andExpect(jsonPath("$[0].min").value(120.0))
                .andExpect(jsonPath("$[0].max").isEmpty());
    }

    @Test
    void setsADailyTarget() throws Exception {
        when(targetService.setDaily(eq(Nutrient.SALT), any()))
                .thenReturn(new TargetResponse(Nutrient.SALT, null, new BigDecimal("5.00")));

        mockMvc.perform(put("/api/targets/daily/SALT").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"min\":null,\"max\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.max").value(5.0));
        verify(targetService).setDaily(Nutrient.SALT, new TargetRequest(null, new BigDecimal("5")));
    }

    @Test
    void refusesUnknownNutrientsAndInvalidBounds() throws Exception {
        when(targetService.setDaily(eq(Nutrient.FAT), any())).thenThrow(new BadRequestException("min must not be above max"));

        mockMvc.perform(put("/api/targets/daily/VITAMINS").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/targets/daily/FAT").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"min\":10,\"max\":5}"))
                .andExpect(status().isBadRequest());
    }
}
