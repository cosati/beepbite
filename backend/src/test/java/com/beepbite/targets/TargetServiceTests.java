package com.beepbite.targets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.beepbite.common.BadRequestException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TargetServiceTests {
    private TargetRepository repository;
    private TargetService service;

    @BeforeEach
    void setUp() {
        repository = mock(TargetRepository.class);
        service = new TargetService(repository);
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(repository.findByNutrientAndPeriod(any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void listsEveryNutrientWithNullBoundsWhereNoTargetIsSet() {
        Target protein = new Target(Nutrient.PROTEIN, TargetPeriod.DAILY);
        protein.setBounds(new BigDecimal("120"), null);
        when(repository.findAllByPeriod(TargetPeriod.DAILY)).thenReturn(List.of(protein));

        List<TargetResponse> targets = service.listDaily();

        assertEquals(Nutrient.values().length, targets.size());
        assertEquals(Nutrient.CALORIES, targets.get(0).nutrient());
        assertNull(targets.get(0).min());
        TargetResponse listedProtein = targets.get(1);
        assertEquals(Nutrient.PROTEIN, listedProtein.nutrient());
        assertEquals(new BigDecimal("120"), listedProtein.min());
        assertNull(listedProtein.max());
    }

    @Test
    void createsATargetRoundedToTwoDecimals() {
        TargetResponse saved = service.setDaily(Nutrient.CALORIES,
                new TargetRequest(new BigDecimal("1800.004"), new BigDecimal("2200")));

        assertEquals(new BigDecimal("1800.00"), saved.min());
        assertEquals(new BigDecimal("2200.00"), saved.max());
    }

    @Test
    void updatesAnExistingTarget() {
        Target salt = new Target(Nutrient.SALT, TargetPeriod.DAILY);
        salt.setBounds(null, new BigDecimal("6"));
        when(repository.findByNutrientAndPeriod(Nutrient.SALT, TargetPeriod.DAILY)).thenReturn(Optional.of(salt));

        service.setDaily(Nutrient.SALT, new TargetRequest(null, new BigDecimal("5")));

        assertEquals(new BigDecimal("5.00"), salt.getMaxValue());
        verify(repository).save(salt);
    }

    @Test
    void bothBoundsNullRemovesTheTarget() {
        Target fat = new Target(Nutrient.FAT, TargetPeriod.DAILY);
        when(repository.findByNutrientAndPeriod(Nutrient.FAT, TargetPeriod.DAILY)).thenReturn(Optional.of(fat));

        TargetResponse response = service.setDaily(Nutrient.FAT, new TargetRequest(null, null));

        assertNull(response.min());
        assertNull(response.max());
        verify(repository).delete(fat);
        verify(repository, never()).save(any());
    }

    @Test
    void refusesInvalidBounds() {
        assertThrows(BadRequestException.class, () -> service.setDaily(Nutrient.PROTEIN,
                new TargetRequest(new BigDecimal("100"), new BigDecimal("50"))));
        assertThrows(BadRequestException.class, () -> service.setDaily(Nutrient.PROTEIN,
                new TargetRequest(new BigDecimal("-1"), null)));
        assertThrows(BadRequestException.class, () -> service.setDaily(Nutrient.PROTEIN,
                new TargetRequest(null, new BigDecimal("100000.01"))));
        verify(repository, never()).save(any());
    }
}
