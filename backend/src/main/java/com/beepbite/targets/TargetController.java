package com.beepbite.targets;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TargetController {
    private final TargetService targetService;

    public TargetController(TargetService targetService) {
        this.targetService = targetService;
    }

    @GetMapping("/api/targets/daily")
    public List<TargetResponse> listDaily() {
        return targetService.listDaily();
    }

    @PutMapping("/api/targets/daily/{nutrient}")
    public TargetResponse setDaily(@PathVariable Nutrient nutrient, @RequestBody TargetRequest request) {
        return targetService.setDaily(nutrient, request);
    }
}
