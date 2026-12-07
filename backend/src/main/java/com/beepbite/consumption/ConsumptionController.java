package com.beepbite.consumption;

import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConsumptionController {
    private final ConsumptionService consumptionService;

    public ConsumptionController(ConsumptionService consumptionService) {
        this.consumptionService = consumptionService;
    }

    @PostMapping("/api/entries")
    @ResponseStatus(HttpStatus.CREATED)
    public EntryResponse create(@RequestBody EntryRequest request) {
        return consumptionService.create(request);
    }

    @GetMapping("/api/entries")
    public List<EntryResponse> listDay(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return consumptionService.listDay(date);
    }

    @GetMapping("/api/entries/{id}")
    public EntryResponse get(@PathVariable long id) {
        return consumptionService.get(id);
    }

    @PutMapping("/api/entries/{id}")
    public EntryResponse update(@PathVariable long id, @RequestBody EntryRequest request) {
        return consumptionService.update(id, request);
    }

    @DeleteMapping("/api/entries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        consumptionService.delete(id);
    }

    @GetMapping("/api/products/{productId}/default-portion")
    public DefaultPortion defaultPortion(@PathVariable long productId) {
        return consumptionService.defaultPortion(productId);
    }
}
