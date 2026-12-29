"use strict";
let attemptId;
let deadline;
let clockOffset = 0;
let timerInterval;
let submitting = false;
let pendingSaves = Promise.resolve();
const failedAnswers = new Map();
const submitButton = document.getElementById("submitBtn");
const questionsContainer = document.getElementById("questionsContainer");

function remainingTime() { return deadline - (Date.now() + clockOffset); }
function setInputsDisabled(disabled) {
  questionsContainer.querySelectorAll("input").forEach(input => { input.disabled = disabled; });
}

async function persistAnswer(questionId, selectedOption) {
  try {
    await apiFetch(`/student/attempts/${attemptId}/answers`, {
      method: "POST", body: JSON.stringify({ questionId, selectedOption })
    });
    failedAnswers.delete(questionId);
    if (failedAnswers.size === 0) hideAlert("alertBox");
  } catch (error) {
    failedAnswers.set(questionId, selectedOption);
    showAlert("alertBox", "Answer not saved: " + error.message + " Submit will retry unsaved answers.");
  }
}

questionsContainer.addEventListener("change", event => {
  const input = event.target;
  if (submitting || !input.matches("input[data-question-id]")) return;
  const questionId = Number(input.dataset.questionId);
  const value = input.value;
  pendingSaves = pendingSaves.then(() => persistAnswer(questionId, value));
});

async function submitExam() {
  if (!attemptId || submitting) return;
  submitting = true;
  submitButton.disabled = true;
  setInputsDisabled(true);
  try {
    await pendingSaves;
    if (remainingTime() > 0) {
      for (const [questionId, selectedOption] of Array.from(failedAnswers)) {
        await persistAnswer(questionId, selectedOption);
      }
      if (failedAnswers.size) throw new Error("Some answers are not saved. Check your connection and submit again.");
    }
    await apiFetch(`/student/attempts/${attemptId}/submit`, { method: "POST" });
    clearInterval(timerInterval);
    window.location.href = "result.html";
  } catch (error) {
    showAlert("alertBox", error.message + (remainingTime() <= 0
      ? " Time has expired. The server will grade saved answers; check My Results when connected." : ""));
    submitting = false;
    submitButton.disabled = false;
    setInputsDisabled(remainingTime() <= 0);
  }
}
submitButton.addEventListener("click", submitExam);

function tick() {
  const seconds = Math.max(0, Math.ceil(remainingTime() / 1000));
  document.getElementById("timerBadge").textContent =
    String(Math.floor(seconds / 60)).padStart(2, "0") + ":" + String(seconds % 60).padStart(2, "0");
  if (seconds === 0) {
    clearInterval(timerInterval);
    setInputsDisabled(true);
    submitExam();
  }
}

async function startExam() {
  const examId = new URLSearchParams(window.location.search).get("examId");
  if (!/^\d+$/.test(examId || "")) {
    showAlert("alertBox", "Choose an exam from Available Exams first.");
    return;
  }
  try {
    const response = await apiFetch(`/student/exams/${examId}/start`, { method: "POST" });
    const data = response.data;
    if (data.accessToken) sessionStorage.setItem("token", data.accessToken);
    if (data.completed) { window.location.href = "result.html"; return; }
    attemptId = data.attemptId;
    deadline = new Date(data.deadline).getTime();
    clockOffset = new Date(data.serverTime).getTime() - Date.now();
    document.getElementById("examTitleNav").textContent = data.examTitle;
    questionsContainer.innerHTML = data.questions.map((q, index) => `
      <div class="question-block">
        <h2>Q${index + 1}. ${escapeHtml(q.questionText)} <span class="text-muted">(${q.marks} marks)</span></h2>
        ${q.options.map(option => `<div class="option-row">
          <input type="radio" name="q_${q.id}" id="opt_${option.id}" data-question-id="${q.id}"
            value="${escapeHtml(option.optionLabel)}" ${data.savedAnswers[q.id] === option.optionLabel ? "checked" : ""}>
          <label for="opt_${option.id}">${escapeHtml(option.optionLabel)}. ${escapeHtml(option.optionText)}</label>
        </div>`).join("")}
      </div>`).join("");
    submitButton.disabled = false;
    timerInterval = setInterval(tick, 1000);
    tick();
  } catch (error) { showAlert("alertBox", error.message); }
}

if (requireRole("ROLE_STUDENT")) startExam();
