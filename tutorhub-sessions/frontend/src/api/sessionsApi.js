async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchTutors() {
  return parseResponse(await fetch("/api/tutors"));
}

export async function fetchStudents() {
  return parseResponse(await fetch("/api/students"));
}

export async function fetchSessions({ status = "", studentId = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (studentId) params.set("studentId", studentId);
  const query = params.toString();
  return parseResponse(await fetch(`/api/sessions${query ? `?${query}` : ""}`));
}

export async function createSession(payload) {
  return parseResponse(
    await fetch("/api/sessions", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function confirmSession(sessionId) {
  return parseResponse(
    await fetch(`/api/sessions/${sessionId}/confirm`, {
      method: "PATCH",
    })
  );
}

export async function extendSession(sessionId, extraHours) {
  return parseResponse(
    await fetch(`/api/sessions/${sessionId}/extend`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ extraHours }),
    })
  );
}

export async function fetchSessionExtensions(sessionId) {
  return parseResponse(await fetch(`/api/sessions/${sessionId}/extensions`));
}
