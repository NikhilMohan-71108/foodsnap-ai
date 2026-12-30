package com.foodsnap.foodsnap_backend.repository;

import com.foodsnap.foodsnap_backend.model.Meal;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MealRepository extends JpaRepository<Meal, Long> {

    List<Meal> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = "items")
    Optional<Meal> findWithItemsById(Long id);

    @EntityGraph(attributePaths = "items")
    Optional<Meal> findFirstByImageSha256OrderByCreatedAtDesc(String imageSha256);
}
