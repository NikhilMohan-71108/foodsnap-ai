import { useEffect, useState } from "react";
import { analyzeMeal, fetchMealById, fetchMeals } from "../api/mealsApi";

const MAX_BYTES = 10 * 1024 * 1024;
const RING_RADIUS = 48;
const RING_CIRC = 2 * Math.PI * RING_RADIUS;

const fmt = (n) => Number(n ?? 0).toFixed(1).replace(/\.0$/, "");

export default function MealAnalyzerPage() {
  const [view, setView] = useState("upload");
  const [file, setFile] = useState(null);
  const [previewUrl, setPreviewUrl] = useState("");
  const [meal, setMeal] = useState(null);
  const [history, setHistory] = useState([]);
  const [portion, setPortion] = useState(1);
  const [dragging, setDragging] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  async function loadHistory() {
    try {
      const data = await fetchMeals();
      setHistory(Array.isArray(data) ? data : []);
    } catch {
      // Backend unreachable
    }
  }

  useEffect(() => {
    loadHistory();
  }, []);

  // Revokes the old preview URL whenever it changes, and on unmount
  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl);
    };
  }, [previewUrl]);

  function clearSelection() {
    setFile(null);
    setPreviewUrl("");
  }

  function applyFile(picked) {
    setError("");
    clearSelection();

    if (!picked) return;
    if (!picked.type.startsWith("image/")) {
      setError("Please select an image file (JPG, PNG, or WebP).");
      return;
    }
    if (picked.size > MAX_BYTES) {
      setError("Image must be 10 MB or smaller.");
      return;
    }

    setFile(picked);
    setPreviewUrl(URL.createObjectURL(picked));
  }

  function handleFileChange(e) {
    applyFile(e.target.files?.[0] || null);
    e.target.value = "";
  }

  function handleDrop(e) {
    e.preventDefault();
    setDragging(false);
    if (loading) return;
    applyFile(e.dataTransfer?.files?.[0] || null);
  }

  async function handleAnalyze(e) {
    e.preventDefault();
    if (!file) {
      setError("Choose a meal photo.");
      return;
    }

    setLoading(true);
    setError("");
    try {
      const analyzed = await analyzeMeal(file);
      setMeal(analyzed);
      setPortion(1);
      setView("details");
      await loadHistory();
    } catch (err) {
      setError(err.message || "Request failed.");
      setView("upload");
    } finally {
      setLoading(false);
    }
  }

  async function handleOpenHistoryMeal(id) {
    setError("");
    try {
      const detail = await fetchMealById(id);
      clearSelection();
      setMeal(detail);
      setPortion(1);
      setView("details");
    } catch (err) {
      setError(err.message || "Request failed.");
    }
  }

  function handleScanAnother() {
    clearSelection();
    setMeal(null);
    setPortion(1);
    setError("");
    setView("upload");
  }

  const items = Array.isArray(meal?.items) ? meal.items : [];
  const totalKcal = Math.round(Number(meal?.totalCalories ?? 0) * portion);
  const protein = Number(meal?.totalProtein ?? 0) * portion;
  const carbs = Number(meal?.totalCarbs ?? 0) * portion;
  const fat = Number(meal?.totalFat ?? 0) * portion;

  const pKcal = protein * 4;
  const cKcal = carbs * 4;
  const fKcal = fat * 9;
  const kcalTotal = pKcal + cKcal + fKcal;

  const pPct = kcalTotal > 0 ? (pKcal / kcalTotal) * 100 : 0;
  const cPct = kcalTotal > 0 ? (cKcal / kcalTotal) * 100 : 0;
  const fPct = kcalTotal > 0 ? (fKcal / kcalTotal) * 100 : 0;

  const pLen = (pPct / 100) * RING_CIRC;
  const cLen = (cPct / 100) * RING_CIRC;
  const fLen = (fPct / 100) * RING_CIRC;

  return (
    <div className="fs-page">
      <header className="fs-header">
        <div className="fs-brand">
          <div className="fs-logo" aria-hidden="true">
            <svg
              width="20"
              height="20"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
            >
              <path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z" />
              <circle cx="12" cy="13" r="3" />
            </svg>
          </div>
          <div>
            <span className="fs-badge">FoodSnap AI</span>
            <h1>Meal Macro Analyzer</h1>
          </div>
        </div>

        {view === "details" && (
          <button
            type="button"
            className="fs-ghost-btn"
            onClick={handleScanAnother}
          >
            + Scan Another Meal
          </button>
        )}
      </header>

      {/* Errors show on both views */}
      {error && (
        <div className="fs-alert" role="alert">
          <div className="fs-alert-body">
            <svg
              width="18"
              height="18"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <circle cx="12" cy="12" r="10" />
              <line x1="12" y1="8" x2="12" y2="12" />
              <line x1="12" y1="16" x2="12.01" y2="16" />
            </svg>
            <span>{error}</span>
          </div>
          <button
            type="button"
            className="fs-alert-close"
            onClick={() => setError("")}
            aria-label="Dismiss error"
          >
            Dismiss
          </button>
        </div>
      )}

      {view === "upload" ? (
        <section className="fs-card fs-center">
          <div className="fs-upload-inner">
            <div className="fs-upload-head">
              <h2>Upload Meal Photo</h2>
              <p>
                Drag in a photo of your plate to identify dishes and estimate
                calories and macros.
              </p>
            </div>

            <form onSubmit={handleAnalyze} className="fs-form">
              <label
                className={`fs-dropzone ${dragging ? "is-dragging" : ""} ${
                  previewUrl ? "has-preview" : ""
                }`}
                onDragEnter={(e) => {
                  e.preventDefault();
                  setDragging(true);
                }}
                onDragOver={(e) => {
                  e.preventDefault();
                  setDragging(true);
                }}
                onDragLeave={(e) => {
                  e.preventDefault();
                  setDragging(false);
                }}
                onDrop={handleDrop}
              >
                <input
                  type="file"
                  accept="image/*"
                  onChange={handleFileChange}
                  disabled={loading}
                  hidden
                />

                {previewUrl ? (
                  <div className="fs-preview-wrap">
                    <img
                      src={previewUrl}
                      alt={file?.name || "Meal preview"}
                      className="fs-preview"
                    />
                    {loading && (
                      <div className="fs-scan-overlay">
                        <span className="fs-scan-line" />
                        <span className="fs-scan-pill">Analyzing dishes…</span>
                      </div>
                    )}
                  </div>
                ) : (
                  <div className="fs-drop-copy">
                    <div className="fs-drop-icon" aria-hidden="true">
                      <svg
                        width="24"
                        height="24"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="1.8"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                      >
                        <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                        <polyline points="17 8 12 3 7 8" />
                        <line x1="12" y1="3" x2="12" y2="15" />
                      </svg>
                    </div>
                    <strong>
                      Drag &amp; drop an image, or <span>browse</span>
                    </strong>
                    <span>JPG, PNG, or WebP · Max 10 MB</span>
                  </div>
                )}
              </label>

              {file && (
                <div className="fs-file-meta">
                  <div className="fs-file-info">
                    <span className="fs-file-dot" />
                    <span className="fs-file-name">{file.name}</span>
                    <span className="fs-file-size">
                      {(file.size / (1024 * 1024)).toFixed(2)} MB
                    </span>
                  </div>
                  <button
                    type="button"
                    className="fs-remove-btn"
                    onClick={clearSelection}
                    disabled={loading}
                  >
                    Remove
                  </button>
                </div>
              )}

              <button
                type="submit"
                className="fs-primary-btn"
                disabled={loading}
              >
                {loading ? "Analyzing…" : "Analyze Meal"}
              </button>
            </form>
          </div>
        </section>
      ) : (
        meal && (
          <section className="fs-card fs-details-card">
            <div className="fs-summary-pane">
              <div className="fs-details-meta">
                {previewUrl && (
                  <img
                    src={previewUrl}
                    alt={meal.imageName || "Analyzed meal"}
                    className="fs-thumb"
                  />
                )}
                <div className="fs-title-block">
                  <h2>{meal.imageName}</h2>
                  {meal.createdAt && (
                    <small className="fs-muted">
                      {new Date(meal.createdAt).toLocaleString(undefined, {
                        month: "short",
                        day: "numeric",
                        hour: "numeric",
                        minute: "2-digit",
                      })}
                    </small>
                  )}
                </div>
              </div>

              <div className="fs-ring-row">
                <div className="fs-ring-wrap">
                  <svg
                    viewBox="0 0 120 120"
                    className="fs-ring"
                    aria-label="Macro calorie breakdown"
                  >
                    <circle
                      cx="60"
                      cy="60"
                      r={RING_RADIUS}
                      className="fs-ring-track"
                    />
                    <circle
                      cx="60"
                      cy="60"
                      r={RING_RADIUS}
                      className="fs-ring-seg p"
                      strokeDasharray={`${pLen} ${RING_CIRC}`}
                      strokeDashoffset="0"
                    />
                    <circle
                      cx="60"
                      cy="60"
                      r={RING_RADIUS}
                      className="fs-ring-seg c"
                      strokeDasharray={`${cLen} ${RING_CIRC}`}
                      strokeDashoffset={-pLen}
                    />
                    <circle
                      cx="60"
                      cy="60"
                      r={RING_RADIUS}
                      className="fs-ring-seg f"
                      strokeDasharray={`${fLen} ${RING_CIRC}`}
                      strokeDashoffset={-(pLen + cLen)}
                    />
                  </svg>
                  <div className="fs-ring-center">
                    <strong>{totalKcal}</strong>
                    <span>kcal</span>
                  </div>
                </div>

                <div className="fs-macros">
                  <div className="fs-tile">
                    <span>
                      <i className="fs-swatch p" />
                      Protein
                    </span>
                    <strong>{fmt(protein)}g</strong>
                  </div>
                  <div className="fs-tile">
                    <span>
                      <i className="fs-swatch c" />
                      Carbs
                    </span>
                    <strong>{fmt(carbs)}g</strong>
                  </div>
                  <div className="fs-tile">
                    <span>
                      <i className="fs-swatch f" />
                      Fat
                    </span>
                    <strong>{fmt(fat)}g</strong>
                  </div>
                </div>
              </div>

              {kcalTotal > 0 && (
                <div className="fs-bar-block">
                  <div className="fs-bar-label">
                    <span>Macro split (by kcal)</span>
                    <span>
                      {Math.round(pPct)}% · {Math.round(cPct)}% ·{" "}
                      {Math.round(fPct)}%
                    </span>
                  </div>
                  <div className="fs-bar" aria-label="Macro split">
                    <span style={{ width: `${pPct}%` }} className="p" />
                    <span style={{ width: `${cPct}%` }} className="c" />
                    <span style={{ width: `${fPct}%` }} className="f" />
                  </div>
                </div>
              )}
            </div>

            <div className="fs-items-pane">
              <div className="fs-items-head">
                <h3>Dish Breakdown</h3>
                <label className="fs-portion">
                  <span>Portion</span>
                  <input
                    type="range"
                    min="0.5"
                    max="2"
                    step="0.25"
                    value={portion}
                    onChange={(e) => setPortion(Number(e.target.value))}
                  />
                  <strong>{portion}×</strong>
                </label>
              </div>

              {items.length > 0 ? (
                <ul className="fs-items">
                  {items.map((item, idx) => (
                    <li key={item.id ?? idx} className="fs-item-row">
                      <div className="fs-item-copy">
                        <strong>{item.foodName}</strong>
                        <small className="fs-muted">
                          {item.grams
                            ? `${Math.round(Number(item.grams) * portion)}g · `
                            : ""}
                          P {fmt(Number(item.protein ?? 0) * portion)}g · C{" "}
                          {fmt(Number(item.carbs ?? 0) * portion)}g · F{" "}
                          {fmt(Number(item.fat ?? 0) * portion)}g
                        </small>
                      </div>
                      <strong className="fs-item-kcal">
                        {Math.round(Number(item.calories ?? 0) * portion)} kcal
                      </strong>
                    </li>
                  ))}
                </ul>
              ) : (
                <p className="fs-muted">
                  No individual dishes were identified for this meal.
                </p>
              )}
            </div>
          </section>
        )
      )}

      <section className="fs-history">
        <div className="fs-history-head">
          <h2>Recent Meals</h2>
          <span className="fs-count-pill">{history.length}</span>
        </div>

        {history.length > 0 ? (
          <div className="fs-history-grid">
            {history.map((entry) => {
              const isActive = view === "details" && meal?.id === entry.id;
              return (
                <button
                  key={entry.id}
                  type="button"
                  className={`fs-history-tile ${isActive ? "is-active" : ""}`}
                  disabled={loading}
                  onClick={() => handleOpenHistoryMeal(entry.id)}
                >
                  <div className="fs-history-top">
                    <strong>{entry.imageName}</strong>
                    <span className="fs-history-kcal">
                      {Math.round(Number(entry.totalCalories ?? 0))} kcal
                    </span>
                  </div>
                  {(entry.totalProtein != null ||
                    entry.totalCarbs != null ||
                    entry.totalFat != null) && (
                    <small className="fs-muted">
                      P {fmt(entry.totalProtein)}g · C {fmt(entry.totalCarbs)}g
                      · F {fmt(entry.totalFat)}g
                    </small>
                  )}
                </button>
              );
            })}
          </div>
        ) : (
          <div className="fs-empty-history">
            Your analyzed meals will show up here for quick lookup.
          </div>
        )}
      </section>
    </div>
  );
}
