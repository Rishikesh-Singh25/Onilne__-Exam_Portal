/**
 * Shared frontend helper for every page. Centralizing fetch here
 * means: (1) the JWT is attached consistently on every call, and
 * (2) a 401 from ANY page automatically bounces back to login,
 * instead of each page handling auth failure differently.
 */
"use strict";
const API_BASE = "/api";

// Do not retain tokens from older releases that used persistent local storage.
for (const key of ["token", "role", "name", "userId"]) localStorage.removeItem(key);

function getToken() { return sessionStorage.getItem("token"); }
function getRole() { return sessionStorage.getItem("role"); }
function getName() { return sessionStorage.getItem("name"); }
function getUserId() { return sessionStorage.getItem("userId"); }

function setAuth(data) {
  sessionStorage.setItem("token", data.token);
  sessionStorage.setItem("role", data.role);
  sessionStorage.setItem("name", data.name);
  sessionStorage.setItem("userId", data.userId);
}

function clearAuth() {
  for (const key of ["token", "role", "name", "userId"]) sessionStorage.removeItem(key);
}

function logout() {
  clearAuth();
  window.location.href = "/pages/login.html";
}

/** Call at the top of any protected page. Redirects to login if
 *  there's no token, or to the correct dashboard if the role
 *  doesn't match what this page expects. */
function requireRole(expectedRole) {
  const token = getToken();
  const role = getRole();

  if (!token) {
    window.location.href = "/pages/login.html";
    return false;
  }
  if (role !== expectedRole) {
    window.location.href = role === "ROLE_ADMIN"
      ? "/pages/admin-dashboard.html"
      : "/pages/student-dashboard.html";
    return false;
  }
  return true;
}

/**
 * Wraps fetch() with the Authorization header, JSON parsing, and
 * consistent error handling. Every page's JS should call this
 * instead of the raw fetch() API.
 */
async function apiFetch(path, options = {}) {
  const headers = Object.assign({ "Content-Type": "application/json" }, options.headers || {});
  const token = getToken();
  if (token) headers["Authorization"] = "Bearer " + token;

  const res = await fetch(API_BASE + path, Object.assign({ signal: AbortSignal.timeout(20000) }, options, { headers }));

  let body = null;
  try { body = await res.json(); } catch (e) { /* empty body, e.g. some 204s */ }

  if (res.status === 401 && !path.startsWith("/auth/")) {
    clearAuth();
    window.location.href = "/pages/login.html";
    throw new Error("Session expired. Please log in again.");
  }

  if (!res.ok) {
    const message = body && body.message ? body.message : ("Request failed with status " + res.status);
    throw new Error(message);
  }

  return body;
}

function showAlert(elementId, message, type = "error") {
  const el = document.getElementById(elementId);
  if (!el) return;
  el.textContent = message;
  el.className = "alert " + type;
  el.style.display = "block";
}

function hideAlert(elementId) {
  const el = document.getElementById(elementId);
  if (el) el.style.display = "none";
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, char => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[char]);
}

function formatDate(value) {
  return new Date(value.endsWith("Z") ? value : value + "Z").toLocaleString();
}

document.addEventListener("click", event => {
  if (event.target.closest('[data-action="logout"]')) logout();
});
