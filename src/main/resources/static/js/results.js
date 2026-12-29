"use strict";
const adminResults = window.location.pathname.endsWith("admin-results.html");
async function loadResults() {
  const list = document.getElementById("resultsList");
  try {
    const { data: results } = await apiFetch(adminResults ? "/admin/results" : "/student/results");
    if (results.length === 0) { list.textContent = "No results yet."; return; }
    list.innerHTML = `<div class="card"><table><thead><tr>
      ${adminResults ? "<th>Student</th><th>Email</th>" : ""}
      <th>Exam</th><th>Score</th><th>Percentage</th><th>Status</th><th>Date</th></tr></thead><tbody>
      ${results.map(result => `<tr>
        ${adminResults ? `<td>${escapeHtml(result.studentName)}</td><td>${escapeHtml(result.studentEmail)}</td>` : ""}
        <td>${escapeHtml(result.examTitle)}</td><td>${escapeHtml(result.marksObtained)} / ${escapeHtml(result.totalMarks)}</td>
        <td>${escapeHtml(result.percentage)}%</td>
        <td><span class="badge ${result.resultStatus === "PASS" ? "pass" : "fail"}">${escapeHtml(result.resultStatus)}</span></td>
        <td>${escapeHtml(formatDate(result.createdAt))}</td></tr>`).join("")}
      </tbody></table></div>`;
  } catch (error) { showAlert("alertBox", error.message); }
}
if (requireRole(adminResults ? "ROLE_ADMIN" : "ROLE_STUDENT")) loadResults();
