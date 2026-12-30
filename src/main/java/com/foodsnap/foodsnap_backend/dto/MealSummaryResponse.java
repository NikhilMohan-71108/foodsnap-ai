package com.foodsnap.foodsnap_backend.dto;

import com.foodsnap.foodsnap_backend.model.Meal;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Matches MealAnalyzerPage history tile shape: id, imageName, createdAt, totalCalories, totals.
 */
public record MealSummaryResponse(
        Long id,
        String imageName,
        LocalDateTime createdAt,
        BigDecimal totalCalories,
        BigDecimal totalProtein,
        BigDecimal totalCarbs,
        BigDecimal totalFat
) {
    public static MealSummaryResponse from(Meal meal) {
        return new MealSummaryResponse(
                meal.getId(),
                meal.getImageFilename() != null ? meal.getImageFilename() : meal.getTitle(),
                meal.getCreatedAt(),
                meal.getTotalCalories(),
                meal.getTotalProteinG(),
                meal.getTotalCarbsG(),
                meal.getTotalFatG()
        );
    }
}
