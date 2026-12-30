package com.foodsnap.foodsnap_backend.repository;

import com.foodsnap.foodsnap_backend.model.MealItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MealItemRepository extends JpaRepository<MealItem, Long> {

    List<MealItem> findByMealIdOrderByIdAsc(Long mealId);
}
