package com.foodsnap.foodsnap_backend.controller;

import com.foodsnap.foodsnap_backend.dto.MealResponse;
import com.foodsnap.foodsnap_backend.dto.MealSummaryResponse;
import com.foodsnap.foodsnap_backend.service.MealService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/meals")
public class MealController {

    private final MealService mealService;

    public MealController(MealService mealService) {
        this.mealService = mealService;
    }

    @PostMapping(value = "/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MealResponse> analyzeMeal(@RequestParam("file") MultipartFile file) {
        MealResponse response = mealService.analyzeMeal(file);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public List<MealSummaryResponse> getMeals() {
        return mealService.getMeals();
    }

    @GetMapping("/{id}")
    public MealResponse getMealById(@PathVariable Long id) {
        return mealService.getMealById(id);
    }
}
