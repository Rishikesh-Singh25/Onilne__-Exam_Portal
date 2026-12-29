"use strict";
let examsById = new Map();
async function loadExams() {
  const list = document.getElementById("examList");
  try {
    const { data: exams } = await apiFetch("/admin/exams");
    examsById = new Map(exams.map(exam => [String(exam.id), exam]));
    if (!exams.length) { list.textContent = "No exams created yet."; return; }
    list.innerHTML = exams.map(exam => `<div class="card"><div class="flex-between">
      <h2>${escapeHtml(exam.title)} <span class="badge ${exam.status === "PUBLISHED" ? "published" : "draft"}">${escapeHtml(exam.status)}</span></h2>
      <span>${exam.duration} min · ${exam.totalMarks} marks</span></div>
      <p class="text-muted">${escapeHtml(exam.description)}</p>
      <a href="manage-questions.html?examId=${exam.id}" class="btn small">Manage Questions</a>
      <button class="btn small secondary" data-action="edit" data-id="${exam.id}">Edit</button>
      <button class="btn small" data-action="${exam.status === "PUBLISHED" ? "unpublish" : "publish"}" data-id="${exam.id}">${exam.status === "PUBLISHED" ? "Unpublish" : "Publish"}</button>
      <button class="btn small danger" data-action="delete" data-id="${exam.id}">Delete</button></div>`).join("");
  } catch (error) { showAlert("alertBox", error.message); }
}
function resetForm() {
  document.getElementById("examForm").reset();
  document.getElementById("examId").value = "";
  document.getElementById("formTitle").textContent = "Create New Exam";
  document.getElementById("submitBtn").textContent = "Create Exam";
  document.getElementById("cancelEditBtn").style.display = "none";
}
document.getElementById("cancelEditBtn").addEventListener("click", resetForm);
document.getElementById("examList").addEventListener("click", async event => {
  const button = event.target.closest("button[data-action]");
  if (!button) return;
  const { id, action } = button.dataset;
  const exam = examsById.get(id);
  if (!exam) return;
  if (action === "edit") {
    for (const field of ["title", "description", "duration", "passingMarks"]) {
      document.getElementById(field).value = exam[field] ?? "";
    }
    document.getElementById("examId").value = id;
    document.getElementById("formTitle").textContent = "Edit Exam";
    document.getElementById("submitBtn").textContent = "Update Exam";
    document.getElementById("cancelEditBtn").style.display = "inline-block";
    window.scrollTo(0, 0);
    return;
  }
  if (action === "delete" && !confirm("Delete this draft exam and its questions? Exams with attempts cannot be deleted.")) return;
  button.disabled = true;
  try {
    await apiFetch(`/admin/exams/${id}${action === "delete" ? "" : "/" + action}`, {
      method: action === "delete" ? "DELETE" : "PATCH"
    });
    await loadExams();
  } catch (error) { showAlert("alertBox", error.message); button.disabled = false; }
});
document.getElementById("examForm").addEventListener("submit", async event => {
  event.preventDefault();
  hideAlert("alertBox");
  const button = document.getElementById("submitBtn");
  button.disabled = true;
  const id = document.getElementById("examId").value;
  const payload = {
    title: document.getElementById("title").value.trim(),
    description: document.getElementById("description").value.trim(),
    duration: Number(document.getElementById("duration").value),
    passingMarks: Number(document.getElementById("passingMarks").value)
  };
  try {
    await apiFetch("/admin/exams" + (id ? "/" + id : ""), {
      method: id ? "PUT" : "POST", body: JSON.stringify(payload)
    });
    resetForm();
    showAlert("alertBox", "Exam saved. Only drafts without attempts can be edited.", "success");
    await loadExams();
  } catch (error) { showAlert("alertBox", error.message); }
  finally { button.disabled = false; }
});
if (requireRole("ROLE_ADMIN")) loadExams();
