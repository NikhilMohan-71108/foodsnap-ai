package com.foodsnap.foodsnap_backend.repository;

import com.foodsnap.foodsnap_backend.model.NutritionCache;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface NutritionCacheRepository extends JpaRepository<NutritionCache, Long> {

    Optional<NutritionCache> findByFoodKey(String foodKey);
}
