package com.foodsnap.foodsnap_backend.service;

import com.foodsnap.foodsnap_backend.dto.MealResponse;
import com.foodsnap.foodsnap_backend.dto.MealSummaryResponse;
import com.foodsnap.foodsnap_backend.exception.BadRequestException;
import com.foodsnap.foodsnap_backend.exception.ResourceNotFoundException;
import com.foodsnap.foodsnap_backend.model.AnalysisStatus;
import com.foodsnap.foodsnap_backend.model.Meal;
import com.foodsnap.foodsnap_backend.model.MealItem;
import com.foodsnap.foodsnap_backend.model.MealType;
import com.foodsnap.foodsnap_backend.model.NutritionCache;
import com.foodsnap.foodsnap_backend.model.NutritionCacheSource;
import com.foodsnap.foodsnap_backend.model.NutritionSource;
import com.foodsnap.foodsnap_backend.repository.MealRepository;
import com.foodsnap.foodsnap_backend.repository.NutritionCacheRepository;
import com.foodsnap.foodsnap_backend.service.GeminiVisionService.GeminiAnalysisOutput;
import com.foodsnap.foodsnap_backend.service.GeminiVisionService.GeminiFoodItem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

@Service
public class MealService {

    private static final long MAX_IMAGE_BYTES = 10L * 1024L * 1024L;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal MIN_QUANTITY = new BigDecimal("0.01");

    private final MealRepository mealRepository;
    private final NutritionCacheRepository nutritionCacheRepository;
    private final GeminiVisionService geminiVisionService;
    private final long cacheTtlHours;

    public MealService(
            MealRepository mealRepository,
            NutritionCacheRepository nutritionCacheRepository,
            GeminiVisionService geminiVisionService,
            @Value("${app.nutrition.cache-ttl-hours:24}") long cacheTtlHours
    ) {
        this.mealRepository = mealRepository;
        this.nutritionCacheRepository = nutritionCacheRepository;
        this.geminiVisionService = geminiVisionService;
        this.cacheTtlHours = Math.max(cacheTtlHours, 1L);
    }

    @Transactional
    public MealResponse analyzeMeal(MultipartFile file) {
        validateImage(file);

        byte[] imageBytes = readBytes(file);
        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        String contentType = file.getContentType();
        String sha256 = computeSha256(imageBytes);

        GeminiAnalysisOutput analysis = geminiVisionService.analyze(imageBytes, contentType);
        List<GeminiFoodItem> detectedItems = analysis.payload().items() != null
                ? analysis.payload().items()
                : List.of();

        Meal meal = new Meal();
        meal.setTitle(truncate(defaultIfBlank(analysis.payload().title(), originalFilename), 150));
        meal.setMealType(MealType.UNSPECIFIED);
        meal.setImageFilename(truncate(originalFilename, 255));
        meal.setImageContentType(truncate(contentType, 100));
        meal.setImageSizeBytes((long) imageBytes.length);
        meal.setImageSha256(sha256);
        meal.setAiProvider("gemini");
        meal.setAiModel(truncate(geminiVisionService.getModel(), 100));
        meal.setAnalysisStatus(AnalysisStatus.COMPLETED);
        meal.setRawAiResponse(analysis.rawResponseJson());

        LocalDateTime now = LocalDateTime.now();

        for (GeminiFoodItem aiItem : detectedItems) {
            String foodName = truncate(defaultIfBlank(aiItem.foodName(), "Unknown food"), 150);
            String normalizedName = truncate(normalizeKey(foodName), 150);

            MealItem item = new MealItem();
            item.setFoodName(foodName);
            item.setNormalizedName(normalizedName);
            item.setQuantity(sanitizeQuantity(aiItem.quantity()));
            item.setUnit(truncate(defaultIfBlank(aiItem.unit(), "serving"), 50));
            item.setEstimatedGrams(aiItem.estimatedGrams() != null
                    ? GeminiVisionService.nonNegativeScaled(aiItem.estimatedGrams(), 2)
                    : null);
            item.setCalories(GeminiVisionService.nonNegativeScaled(aiItem.calories(), 2));
            item.setProteinG(GeminiVisionService.nonNegativeScaled(aiItem.protein(), 2));
            item.setCarbsG(GeminiVisionService.nonNegativeScaled(aiItem.carbs(), 2));
            item.setFatG(GeminiVisionService.nonNegativeScaled(aiItem.fat(), 2));
            item.setFiberG(GeminiVisionService.nonNegativeScaled(aiItem.fiber(), 2));
            item.setConfidence(clampConfidence(aiItem.confidence()));
            item.setNutritionSource(NutritionSource.GEMINI_ESTIMATE);
            item.setUserEdited(false);

            meal.addItem(item);
            upsertNutritionCache(item, now);
        }

        meal.recalculateTotals();
        Meal saved = mealRepository.save(meal);
        return MealResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<MealSummaryResponse> getMeals() {
        return mealRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(MealSummaryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MealResponse getMealById(Long id) {
        Meal meal = mealRepository.findWithItemsById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meal not found with id " + id));
        return MealResponse.from(meal);
    }

    private void upsertNutritionCache(MealItem item, LocalDateTime now) {
        BigDecimal grams = item.getEstimatedGrams();
        if (grams == null || grams.signum() <= 0) {
            return;
        }

        NutritionCache cache = nutritionCacheRepository.findByFoodKey(item.getNormalizedName())
                .orElseGet(NutritionCache::new);

        // Preserve verified external/manual nutrition entries instead of overwriting with AI estimates
        if (cache.getId() != null
                && cache.getSource() != NutritionCacheSource.GEMINI_ESTIMATE
                && cache.getExpiresAt() != null
                && cache.getExpiresAt().isAfter(now)) {
            return;
        }

        cache.setFoodKey(item.getNormalizedName());
        cache.setDisplayName(item.getFoodName());
        cache.setSource(NutritionCacheSource.GEMINI_ESTIMATE);
        cache.setCaloriesPer100g(scalePer100g(item.getCalories(), grams));
        cache.setProteinPer100g(scalePer100g(item.getProteinG(), grams));
        cache.setCarbsPer100g(scalePer100g(item.getCarbsG(), grams));
        cache.setFatPer100g(scalePer100g(item.getFatG(), grams));
        cache.setFiberPer100g(scalePer100g(item.getFiberG(), grams));
        cache.setDefaultServingGrams(grams);
        cache.setFetchedAt(now);
        cache.setExpiresAt(now.plusHours(cacheTtlHours));

        nutritionCacheRepository.save(cache);
    }

    private void validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Choose a meal photo.");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            throw new BadRequestException("Please select an image file.");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw new BadRequestException("Image must be 10 MB or smaller.");
        }
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Could not read the uploaded image.");
        }
    }

    private BigDecimal scalePer100g(BigDecimal value, BigDecimal grams) {
        return value.multiply(HUNDRED).divide(grams, 2, RoundingMode.HALF_UP);
    }

    private BigDecimal sanitizeQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.compareTo(MIN_QUANTITY) < 0) {
            return BigDecimal.ONE.setScale(2, RoundingMode.HALF_UP);
        }
        return quantity.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal clampConfidence(BigDecimal confidence) {
        if (confidence == null) {
            return null;
        }
        if (confidence.signum() < 0) {
            return BigDecimal.ZERO.setScale(3, RoundingMode.HALF_UP);
        }
        if (confidence.compareTo(BigDecimal.ONE) > 0) {
            return BigDecimal.ONE.setScale(3, RoundingMode.HALF_UP);
        }
        return confidence.setScale(3, RoundingMode.HALF_UP);
    }

    private String sanitizeFilename(String filename) {
        String safe = defaultIfBlank(filename, "meal-photo.jpg");
        int slash = Math.max(safe.lastIndexOf('/'), safe.lastIndexOf('\\'));
        return slash >= 0 ? safe.substring(slash + 1) : safe;
    }

    private String normalizeKey(String name) {
        return name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private String defaultIfBlank(String value, String fallback) {
        return value != null && !value.isBlank() ? value.trim() : fallback;
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private String computeSha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }
}
