"use strict";
async function loadExams() {
  const list = document.getElementById("examList");
  try {
    const { data: exams } = await apiFetch("/student/exams");
    if (exams.length === 0) { list.textContent = "No exams are published yet. Check back later."; return; }
    list.innerHTML = exams.map(exam => `<div class="card">
      <div class="flex-between"><h2>${escapeHtml(exam.title)}</h2><span>${exam.duration} min</span></div>
      <p class="text-muted">${escapeHtml(exam.description)}</p>
      <table><tr><td>Questions</td><td>${exam.numberOfQuestions}</td></tr>
        <tr><td>Total Marks</td><td>${exam.totalMarks}</td></tr>
        <tr><td>Passing Marks</td><td>${exam.passingMarks}</td></tr></table>
      <a href="exam.html?examId=${exam.id}" class="btn">Start / Resume Exam</a></div>`).join("");
  } catch (error) { showAlert("alertBox", error.message); }
}
if (requireRole("ROLE_STUDENT")) loadExams();
