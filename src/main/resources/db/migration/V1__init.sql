-- Initial FoodSnap AI schema (MySQL 8+)
-- Supports multi-item Gemini vision meal analysis, portion edits, and nutrition caching.

CREATE TABLE meals (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    title              VARCHAR(150)  NULL,
    meal_type          VARCHAR(32)   NOT NULL DEFAULT 'UNSPECIFIED',
    image_filename     VARCHAR(255)  NULL,
    image_content_type VARCHAR(100)  NULL,
    image_size_bytes   BIGINT        NULL,
    image_sha256       CHAR(64)      NULL,
    total_calories     DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    total_protein_g    DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    total_carbs_g      DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    total_fat_g        DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    total_fiber_g      DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    ai_provider        VARCHAR(50)   NOT NULL DEFAULT 'gemini',
    ai_model           VARCHAR(100)  NULL,
    analysis_status    VARCHAR(32)   NOT NULL DEFAULT 'COMPLETED',
    raw_ai_response    JSON          NULL,
    notes              VARCHAR(500)  NULL,
    eaten_at           DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    created_at         DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at         DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_meals_eaten_at (eaten_at),
    KEY idx_meals_image_sha256 (image_sha256),
    KEY idx_meals_analysis_status (analysis_status),
    CONSTRAINT chk_meals_type CHECK (meal_type IN ('BREAKFAST', 'LUNCH', 'DINNER', 'SNACK', 'UNSPECIFIED')),
    CONSTRAINT chk_meals_status CHECK (analysis_status IN ('PENDING', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_meals_totals_non_negative CHECK (
        total_calories >= 0.00 AND
        total_protein_g >= 0.00 AND
        total_carbs_g >= 0.00 AND
        total_fat_g >= 0.00 AND
        total_fiber_g >= 0.00
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE meal_items (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    meal_id           BIGINT        NOT NULL,
    food_name         VARCHAR(150)  NOT NULL,
    normalized_name   VARCHAR(150)  NOT NULL,
    quantity          DECIMAL(8,2)  NOT NULL DEFAULT 1.00,
    unit              VARCHAR(50)   NOT NULL DEFAULT 'serving',
    estimated_grams   DECIMAL(8,2)  NULL,
    calories          DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    protein_g         DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    carbs_g           DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    fat_g             DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    fiber_g           DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    confidence        DECIMAL(4,3)  NULL,
    nutrition_source  VARCHAR(32)   NOT NULL DEFAULT 'GEMINI_ESTIMATE',
    is_user_edited    BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at        DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at        DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_meal_items_meal_id (meal_id),
    KEY idx_meal_items_normalized_name (normalized_name),
    CONSTRAINT fk_meal_items_meal
        FOREIGN KEY (meal_id) REFERENCES meals (id)
        ON DELETE CASCADE,
    CONSTRAINT chk_meal_items_quantity_positive CHECK (quantity > 0.00),
    CONSTRAINT chk_meal_items_grams_non_negative CHECK (estimated_grams IS NULL OR estimated_grams >= 0.00),
    CONSTRAINT chk_meal_items_confidence_range CHECK (confidence IS NULL OR (confidence >= 0.000 AND confidence <= 1.000)),
    CONSTRAINT chk_meal_items_macros_non_negative CHECK (
        calories >= 0.00 AND
        protein_g >= 0.00 AND
        carbs_g >= 0.00 AND
        fat_g >= 0.00 AND
        fiber_g >= 0.00
    ),
    CONSTRAINT chk_meal_items_source CHECK (
        nutrition_source IN ('CACHE', 'USDA', 'OPEN_FOOD_FACTS', 'GEMINI_ESTIMATE', 'USER_OVERRIDE')
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE nutrition_cache (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    food_key              VARCHAR(150)  NOT NULL,
    display_name          VARCHAR(150)  NOT NULL,
    source                VARCHAR(32)   NOT NULL,
    external_id           VARCHAR(100)  NULL,
    calories_per_100g     DECIMAL(8,2)  NOT NULL,
    protein_per_100g      DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    carbs_per_100g        DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    fat_per_100g          DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    fiber_per_100g        DECIMAL(8,2)  NOT NULL DEFAULT 0.00,
    default_serving_grams DECIMAL(8,2)  NULL,
    fetched_at            DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    expires_at            DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_nutrition_cache_food_key (food_key),
    KEY idx_nutrition_cache_expires_at (expires_at),
    CONSTRAINT chk_nutrition_cache_source CHECK (
        source IN ('USDA', 'OPEN_FOOD_FACTS', 'GEMINI_ESTIMATE', 'MANUAL')
    ),
    CONSTRAINT chk_nutrition_cache_macros_non_negative CHECK (
        calories_per_100g >= 0.00 AND
        protein_per_100g >= 0.00 AND
        carbs_per_100g >= 0.00 AND
        fat_per_100g >= 0.00 AND
        fiber_per_100g >= 0.00
    ),
    CONSTRAINT chk_nutrition_cache_serving_positive CHECK (
        default_serving_grams IS NULL OR default_serving_grams > 0.00
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
