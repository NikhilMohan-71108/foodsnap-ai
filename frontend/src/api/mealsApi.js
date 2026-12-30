const API_BASE = import.meta.env.VITE_API_BASE_URL || "http://localhost:8080";

async function parseResponse(res) {
  const data = await res.json().catch(() => null);
  if (!res.ok) {
    throw new Error(data?.message || `Request failed (${res.status}).`);
  }
  return data;
}

export async function analyzeMeal(file) {
  const formData = new FormData();
  formData.append("file", file);

  const res = await fetch(`${API_BASE}/api/meals/analyze`, {
    method: "POST",
    body: formData,
  });
  return parseResponse(res);
}

export async function fetchMeals() {
  const res = await fetch(`${API_BASE}/api/meals`);
  return parseResponse(res);
}

export async function fetchMealById(id) {
  const res = await fetch(`${API_BASE}/api/meals/${encodeURIComponent(id)}`);
  return parseResponse(res);
}
