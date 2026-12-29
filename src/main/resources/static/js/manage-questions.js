"use strict";
const examId = new URLSearchParams(window.location.search).get("examId");
async function loadQuestions() {
  try {
    const [exam, questions] = await Promise.all([
      apiFetch(`/admin/exams/${examId}`), apiFetch(`/admin/exams/${examId}/questions`)
    ]);
    document.getElementById("examTitleHeading").textContent = "Questions for: " + exam.data.title;
    document.getElementById("questionList").innerHTML = questions.data.length
      ? questions.data.map((question, index) => `<div class="question-block">
        <h2>Q${index + 1}. ${escapeHtml(question.questionText)}</h2><span>${question.marks} marks</span>
        ${question.options.map(option => `<div class="option-row">${escapeHtml(option.optionLabel)}.
          ${escapeHtml(option.optionText)} ${option.optionLabel === question.correctOption ? "✓ (Correct)" : ""}</div>`).join("")}
        <button class="btn small danger mt-16" data-id="${question.id}">Delete</button></div>`).join("")
      : '<div class="empty-state">No questions added yet.</div>';
  } catch (error) { showAlert("alertBox", error.message); }
}
document.getElementById("questionForm").addEventListener("submit", async event => {
  event.preventDefault();
  const form = event.currentTarget;
  const button = form.querySelector('button[type="submit"]');
  const options = ["A", "B", "C", "D"].map(label => document.getElementById("opt" + label).value.trim());
  while (options.length && !options[options.length - 1]) options.pop();
  const correctOption = document.getElementById("correctOption").value;
  if (options.length < 2 || options.some(option => !option) || correctOption.charCodeAt(0) - 65 >= options.length) {
    showAlert("alertBox", "Fill at least A and B without gaps, and choose an existing correct option.");
    return;
  }
  button.disabled = true;
  try {
    await apiFetch(`/admin/exams/${examId}/questions`, { method: "POST", body: JSON.stringify({
      questionText: document.getElementById("questionText").value.trim(),
      marks: Number(document.getElementById("marks").value), correctOption, options
    }) });
    form.reset();
    showAlert("alertBox", "Question added", "success");
    await loadQuestions();
  } catch (error) { showAlert("alertBox", error.message); }
  finally { button.disabled = false; }
});
document.getElementById("questionList").addEventListener("click", async event => {
  const button = event.target.closest("button[data-id]");
  if (!button || !confirm("Delete this question?")) return;
  button.disabled = true;
  try {
    await apiFetch(`/admin/questions/${button.dataset.id}`, { method: "DELETE" });
    await loadQuestions();
  } catch (error) { showAlert("alertBox", error.message); button.disabled = false; }
});
if (requireRole("ROLE_ADMIN") && /^\d+$/.test(examId || "")) loadQuestions();
