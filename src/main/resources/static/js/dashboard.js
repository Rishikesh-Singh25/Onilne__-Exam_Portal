"use strict";
const adminDashboard = !!document.getElementById("statsCard");
async function loadDashboard() {
  document.getElementById("welcomeText").textContent = "Hi, " + getName();
  const card = document.getElementById(adminDashboard ? "statsCard" : "perfCard");
  try {
    let rows;
    if (adminDashboard) {
      const [exams, results] = await Promise.all([apiFetch("/admin/exams"), apiFetch("/admin/results")]);
      rows = [["Total Exams Created", exams.data.length],
        ["Published Exams", exams.data.filter(exam => exam.status === "PUBLISHED").length],
        ["Total Attempts Graded", results.data.length]];
    } else {
      const { data: p } = await apiFetch("/student/performance");
      rows = [["Total Exams Attempted", p.totalExamsAttempted], ["Passed", p.totalPassed],
        ["Failed", p.totalFailed], ["Average Percentage", p.averagePercentage + "%"],
        ["Best Percentage", p.bestPercentage + "%"]];
    }
    card.innerHTML = `<h2>${adminDashboard ? "Overview" : "Your Performance"}</h2><table>${rows.map(([label, value]) =>
      `<tr><td>${escapeHtml(label)}</td><td><strong>${escapeHtml(value)}</strong></td></tr>`).join("")}</table>`;
  } catch (error) { card.textContent = error.message; }
}
if (requireRole(adminDashboard ? "ROLE_ADMIN" : "ROLE_STUDENT")) loadDashboard();
