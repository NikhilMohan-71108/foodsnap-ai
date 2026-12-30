package com.foodsnap.foodsnap_backend.dto;

import com.foodsnap.foodsnap_backend.model.MealItem;

import java.math.BigDecimal;

/**
 * Matches MealAnalyzerPage item shape: id, foodName, grams, calories, protein, carbs, fat.
 */
public record MealItemResponse(
        Long id,
        String foodName,
        BigDecimal grams,
        BigDecimal calories,
        BigDecimal protein,
        BigDecimal carbs,
        BigDecimal fat
) {
    public static MealItemResponse from(MealItem item) {
        return new MealItemResponse(
                item.getId(),
                item.getFoodName(),
                item.getEstimatedGrams(),
                item.getCalories(),
                item.getProteinG(),
                item.getCarbsG(),
                item.getFatG()
        );
    }
}
