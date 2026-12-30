package com.foodsnap.foodsnap_backend.dto;

import com.foodsnap.foodsnap_backend.model.Meal;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Matches MealAnalyzerPage details shape returned by POST /api/meals/analyze and GET /api/meals/{id}.
 */
public record MealResponse(
        Long id,
        String imageName,
        LocalDateTime createdAt,
        BigDecimal totalCalories,
        BigDecimal totalProtein,
        BigDecimal totalCarbs,
        BigDecimal totalFat,
        List<MealItemResponse> items
) {
    public static MealResponse from(Meal meal) {
        List<MealItemResponse> itemResponses = meal.getItems().stream()
                .map(MealItemResponse::from)
                .toList();

        return new MealResponse(
                meal.getId(),
                meal.getImageFilename() != null ? meal.getImageFilename() : meal.getTitle(),
                meal.getCreatedAt(),
                meal.getTotalCalories(),
                meal.getTotalProteinG(),
                meal.getTotalCarbsG(),
                meal.getTotalFatG(),
                itemResponses
        );
    }
}
