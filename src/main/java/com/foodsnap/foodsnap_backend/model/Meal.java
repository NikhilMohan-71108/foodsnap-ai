package com.foodsnap.foodsnap_backend.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "meals")
@Getter
@Setter
@NoArgsConstructor
public class Meal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "title", length = 150)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(name = "meal_type", nullable = false, length = 32)
    private MealType mealType = MealType.UNSPECIFIED;

    @Column(name = "image_filename", length = 255)
    private String imageFilename;

    @Column(name = "image_content_type", length = 100)
    private String imageContentType;

    @Column(name = "image_size_bytes")
    private Long imageSizeBytes;

    @Column(name = "image_sha256", columnDefinition = "CHAR(64)", length = 64)
    private String imageSha256;

    @Column(name = "total_calories", nullable = false, precision = 8, scale = 2)
    private BigDecimal totalCalories = BigDecimal.ZERO;

    @Column(name = "total_protein_g", nullable = false, precision = 8, scale = 2)
    private BigDecimal totalProteinG = BigDecimal.ZERO;

    @Column(name = "total_carbs_g", nullable = false, precision = 8, scale = 2)
    private BigDecimal totalCarbsG = BigDecimal.ZERO;

    @Column(name = "total_fat_g", nullable = false, precision = 8, scale = 2)
    private BigDecimal totalFatG = BigDecimal.ZERO;

    @Column(name = "total_fiber_g", nullable = false, precision = 8, scale = 2)
    private BigDecimal totalFiberG = BigDecimal.ZERO;

    @Column(name = "ai_provider", nullable = false, length = 50)
    private String aiProvider = "gemini";

    @Column(name = "ai_model", length = 100)
    private String aiModel;

    @Enumerated(EnumType.STRING)
    @Column(name = "analysis_status", nullable = false, length = 32)
    private AnalysisStatus analysisStatus = AnalysisStatus.COMPLETED;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_ai_response", columnDefinition = "json")
    private String rawAiResponse;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "eaten_at", nullable = false)
    private LocalDateTime eatenAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "meal", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<MealItem> items = new ArrayList<>();

    public void addItem(MealItem item) {
        items.add(item);
        item.setMeal(this);
    }

    public void recalculateTotals() {
        BigDecimal calories = BigDecimal.ZERO;
        BigDecimal protein = BigDecimal.ZERO;
        BigDecimal carbs = BigDecimal.ZERO;
        BigDecimal fat = BigDecimal.ZERO;
        BigDecimal fiber = BigDecimal.ZERO;

        for (MealItem item : items) {
            calories = calories.add(nullToZero(item.getCalories()));
            protein = protein.add(nullToZero(item.getProteinG()));
            carbs = carbs.add(nullToZero(item.getCarbsG()));
            fat = fat.add(nullToZero(item.getFatG()));
            fiber = fiber.add(nullToZero(item.getFiberG()));
        }

        this.totalCalories = calories;
        this.totalProteinG = protein;
        this.totalCarbsG = carbs;
        this.totalFatG = fat;
        this.totalFiberG = fiber;
    }

    private BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (eatenAt == null) {
            eatenAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
