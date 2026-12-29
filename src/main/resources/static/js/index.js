"use strict";
if (getToken()) {
  if (getRole() === "ROLE_ADMIN") window.location.replace("/pages/admin-dashboard.html");
  else if (getRole() === "ROLE_STUDENT") window.location.replace("/pages/student-dashboard.html");
}
