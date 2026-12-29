"use strict";
const authForm = document.getElementById("loginForm") || document.getElementById("registerForm");
authForm.addEventListener("submit", async event => {
  event.preventDefault();
  hideAlert("alertBox");
  const button = authForm.querySelector('button[type="submit"]');
  button.disabled = true;
  const payload = {
    email: document.getElementById("email").value.trim(),
    password: document.getElementById("password").value
  };
  const registering = authForm.id === "registerForm";
  if (registering) payload.name = document.getElementById("name").value.trim();
  try {
    const response = await apiFetch(registering ? "/auth/register" : "/auth/login", {
      method: "POST", body: JSON.stringify(payload)
    });
    setAuth(response.data);
    window.location.href = response.data.role === "ROLE_ADMIN" ? "admin-dashboard.html" : "student-dashboard.html";
  } catch (error) {
    showAlert("alertBox", error.message);
    button.disabled = false;
  }
});
