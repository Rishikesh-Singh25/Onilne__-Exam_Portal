package exam_portal.exam_portal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import exam_portal.exam_portal.dto.*;
import exam_portal.exam_portal.entity.*;
import exam_portal.exam_portal.exception.*;
import exam_portal.exam_portal.repository.*;
import exam_portal.exam_portal.security.JwtUtil;
import exam_portal.exam_portal.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductionReadinessTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired UserRepository users;
    @Autowired ExamRepository exams;
    @Autowired QuestionRepository questions;
    @Autowired ExamAttemptRepository attempts;
    @Autowired AnswerRepository answers;
    @Autowired ResultRepository results;
    @Autowired ExamService examService;
    @Autowired QuestionService questionService;
    @Autowired StudentExamService studentService;
    @Autowired GradingService grading;
    @Autowired JwtUtil jwt;
    @Autowired PasswordEncoder encoder;

    private User student;
    private User otherStudent;
    private User admin;

    @BeforeEach
    void resetDatabase() {
        SecurityContextHolder.clearContext();
        for (String table : List.of("results", "answers", "exam_attempts", "options", "questions", "exams", "users")) {
            jdbc.update("DELETE FROM " + table);
        }
        String password = encoder.encode("Test-password-123");
        student = users.save(User.builder().name("Student").email("student@example.test")
                .password(password).role(Role.ROLE_STUDENT).build());
        otherStudent = users.save(User.builder().name("Other").email("other@example.test")
                .password(password).role(Role.ROLE_STUDENT).build());
        admin = users.save(User.builder().name("Admin").email("admin@example.test")
                .password(password).role(Role.ROLE_ADMIN).build());
        asStudent();
    }

    private void asStudent() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(student.getEmail(), null, List.of()));
    }

    private String token(User user) {
        SecurityContextHolder.clearContext();
        return "Bearer " + jwt.generateToken(user.getEmail(), user.getRole().name(), user.getId());
    }

    private ExamRequest examRequest() {
        ExamRequest request = new ExamRequest();
        request.setTitle("Concurrency Exam");
        request.setDuration(30);
        request.setPassingMarks(5);
        return request;
    }

    private QuestionRequest questionRequest() {
        QuestionRequest request = new QuestionRequest();
        request.setQuestionText("Pick A");
        request.setMarks(5);
        request.setCorrectOption("A");
        request.setOptions(List.of("Alpha", "Beta"));
        return request;
    }

    private Long publishedExam() {
        Long id = examService.createExam(examRequest()).getId();
        questionService.addQuestion(id, questionRequest());
        questionService.addQuestion(id, questionRequest());
        examService.publishExam(id);
        return id;
    }

    private AnswerRequest answer(Long questionId, String option) {
        AnswerRequest request = new AnswerRequest();
        request.setQuestionId(questionId);
        request.setSelectedOption(option);
        return request;
    }

    private void expire(Long attemptId) {
        jdbc.update("UPDATE exam_attempts SET deadline = ? WHERE id = ?",
                LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1), attemptId);
    }

    private <T> List<T> concurrently(Supplier<T> action) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        Callable<T> task = () -> {
            asStudent();
            ready.countDown();
            try {
                if (!go.await(10, TimeUnit.SECONDS)) throw new AssertionError("Barrier timed out");
                return action.get();
            } finally { SecurityContextHolder.clearContext(); }
        };
        try {
            Future<T> first = pool.submit(task);
            Future<T> second = pool.submit(task);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            return List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
        } finally { pool.shutdownNow(); }
    }

    @Test void registrationCannotChooseAdminRole() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsString(
                Map.of("name", "New", "email", "new@example.test", "password", "Test-password-123", "role", "ROLE_ADMIN"))))
                .andExpect(status().isBadRequest());
        assertThat(users.existsByEmail("new@example.test")).isFalse();
    }

    @Test void publicRegistrationCreatesStudentWithHashedPassword() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsString(
                Map.of("name", "New", "email", "NEW@example.test", "password", "Test-password-123"))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.role").value("ROLE_STUDENT"));
        User user = users.findByEmail("new@example.test").orElseThrow();
        assertThat(user.getPassword()).isNotEqualTo("Test-password-123");
        assertThat(encoder.matches("Test-password-123", user.getPassword())).isTrue();
    }

    @Test void registrationRejectsShortPassword() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content(
                "{\"name\":\"New\",\"email\":\"new@example.test\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test void registrationRejectsPasswordsThatExceedBcryptByteLimit() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsString(
                Map.of("name", "New", "email", "new@example.test", "password", "界".repeat(25)))))
                .andExpect(status().isBadRequest());
    }

    @Test void duplicateRegistrationReturnsConflict() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content(json.writeValueAsString(
                Map.of("name", "New", "email", student.getEmail(), "password", "Test-password-123"))))
                .andExpect(status().isConflict());
    }

    @Test void loginWorksAndPasswordIsNeverReturned() throws Exception {
        mvc.perform(post("/api/auth/login").contentType("application/json").content(
                "{\"email\":\"STUDENT@example.test\",\"password\":\"Test-password-123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.token").isString())
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test void incorrectLoginIsUnauthorized() throws Exception {
        mvc.perform(post("/api/auth/login").contentType("application/json").content(
                "{\"email\":\"student@example.test\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test void anonymousUsersCannotReadExams() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(get("/api/student/exams")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/exams")).andExpect(status().isUnauthorized());
    }

    @Test void rolesCannotAccessEachOthersEndpoints() throws Exception {
        mvc.perform(get("/api/admin/exams").header("Authorization", token(student)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/student/exams").header("Authorization", token(admin)))
                .andExpect(status().isForbidden());
    }

    @Test void healthIsPublicButConfigurationIsNot() throws Exception {
        SecurityContextHolder.clearContext();
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components").doesNotExist());
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    @Test void pagesUseStrictScriptPolicy() throws Exception {
        mvc.perform(get("/pages/login.html")).andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("script-src 'self'")));
    }

    @Test void unknownCorsOriginsAreDenied() throws Exception {
        mvc.perform(options("/api/auth/login").header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "POST")).andExpect(status().isForbidden());
    }

    @Test void emptyExamCannotBePublished() {
        Long id = examService.createExam(examRequest()).getId();
        assertThatThrownBy(() -> examService.publishExam(id)).isInstanceOf(InvalidExamException.class);
    }

    @Test void passingMarksCannotExceedAvailableMarks() {
        ExamRequest request = examRequest();
        request.setPassingMarks(20);
        Long id = examService.createExam(request).getId();
        questionService.addQuestion(id, questionRequest());
        assertThatThrownBy(() -> examService.publishExam(id)).isInstanceOf(InvalidExamException.class);
    }

    @Test void questionChangesRecalculateTotalMarks() {
        Long examId = examService.createExam(examRequest()).getId();
        Long questionId = questionService.addQuestion(examId, questionRequest()).getId();
        assertThat(examService.getExamById(examId).getTotalMarks()).isEqualTo(5);
        QuestionRequest request = questionRequest();
        request.setMarks(8);
        questionService.updateQuestion(questionId, request);
        assertThat(examService.getExamById(examId).getTotalMarks()).isEqualTo(8);
        questionService.deleteQuestion(questionId);
        assertThat(examService.getExamById(examId).getTotalMarks()).isZero();
    }

    @Test void invalidQuestionRollsBackWithoutChangingMarks() {
        Long id = examService.createExam(examRequest()).getId();
        QuestionRequest request = questionRequest();
        request.setCorrectOption("Z");
        assertThatThrownBy(() -> questionService.addQuestion(id, request)).isInstanceOf(InvalidExamException.class);
        assertThat(questions.countByExamId(id)).isZero();
        assertThat(examService.getExamById(id).getTotalMarks()).isZero();
    }

    @Test void publishedExamCannotBeChanged() {
        Long id = publishedExam();
        Long questionId = questions.findByExamId(id).get(0).getId();
        assertThatThrownBy(() -> examService.updateExam(id, examRequest())).isInstanceOf(InvalidExamException.class);
        assertThatThrownBy(() -> questionService.updateQuestion(questionId, questionRequest())).isInstanceOf(InvalidExamException.class);
        assertThatThrownBy(() -> questionService.deleteQuestion(questionId)).isInstanceOf(InvalidExamException.class);
    }

    @Test void unpublishingDoesNotPermitChangesAfterAttemptsExist() {
        Long id = publishedExam();
        studentService.startExam(id);
        examService.unpublishExam(id);
        assertThatThrownBy(() -> questionService.addQuestion(id, questionRequest())).isInstanceOf(InvalidExamException.class);
        assertThatThrownBy(() -> examService.deleteExam(id)).isInstanceOf(InvalidExamException.class);
    }

    @Test void concurrentStartsReturnOneAttempt() throws Exception {
        Long id = publishedExam();
        List<Long> ids = concurrently(() -> studentService.startExam(id).getAttemptId());
        assertThat(ids.get(0)).isEqualTo(ids.get(1));
        assertThat(attempts.count()).isEqualTo(1);
    }

    @Test void resumeRestoresSavedAnswersAndOriginalDeadline() {
        Long id = publishedExam();
        StartExamResponse first = studentService.startExam(id);
        Long questionId = first.getQuestions().get(0).getId();
        studentService.saveAnswer(first.getAttemptId(), answer(questionId, "A"));
        StartExamResponse resumed = studentService.startExam(id);
        assertThat(resumed.getAttemptId()).isEqualTo(first.getAttemptId());
        assertThat(resumed.getDeadline()).isEqualTo(first.getDeadline());
        assertThat(resumed.getSavedAnswers()).containsEntry(questionId, "A");
    }

    @Test void concurrentAnswerSavesCreateOnlyOneRow() throws Exception {
        StartExamResponse start = studentService.startExam(publishedExam());
        Long q = start.getQuestions().get(0).getId();
        concurrently(() -> { studentService.saveAnswer(start.getAttemptId(), answer(q, "A")); return true; });
        assertThat(answers.findByAttemptId(start.getAttemptId())).hasSize(1);
        assertThat(studentService.submitExam(start.getAttemptId()).getMarksObtained()).isEqualTo(5);
    }

    @Test void concurrentSubmissionsReturnSameResult() throws Exception {
        Long id = studentService.startExam(publishedExam()).getAttemptId();
        List<Long> ids = concurrently(() -> studentService.submitExam(id).getId());
        assertThat(ids.get(0)).isEqualTo(ids.get(1));
        assertThat(results.count()).isEqualTo(1);
    }

    @Test void gradingCountsUnansweredQuestionsAndPreventsFurtherSaves() {
        StartExamResponse start = studentService.startExam(publishedExam());
        Long q = start.getQuestions().get(0).getId();
        studentService.saveAnswer(start.getAttemptId(), answer(q, "a"));
        ResultResponse result = studentService.submitExam(start.getAttemptId());
        assertThat(result.getMarksObtained()).isEqualTo(5);
        assertThat(result.getPercentage()).isEqualTo(50.0);
        assertThat(result.getCorrectAnswers()).isEqualTo(1);
        assertThat(result.getWrongAnswers()).isEqualTo(1);
        assertThat(result.getResultStatus()).isEqualTo(ResultStatus.PASS);
        assertThatThrownBy(() -> studentService.saveAnswer(start.getAttemptId(), answer(q, "B")))
                .isInstanceOf(ExamAlreadySubmittedException.class);
    }

    @Test void invalidOptionCannotBeSaved() {
        StartExamResponse start = studentService.startExam(publishedExam());
        assertThatThrownBy(() -> studentService.saveAnswer(start.getAttemptId(), answer(start.getQuestions().get(0).getId(), "Z")))
                .isInstanceOf(InvalidExamException.class);
        assertThat(answers.count()).isZero();
    }

    @Test void cannotAnswerQuestionFromAnotherExam() {
        StartExamResponse start = studentService.startExam(publishedExam());
        Long otherQuestion = questions.findByExamId(publishedExam()).get(0).getId();
        assertThatThrownBy(() -> studentService.saveAnswer(start.getAttemptId(), answer(otherQuestion, "A")))
                .isInstanceOf(InvalidExamException.class);
    }

    @Test void cannotSubmitOrChangeAnotherStudentsAttempt() throws Exception {
        StartExamResponse start = studentService.startExam(publishedExam());
        mvc.perform(post("/api/student/attempts/" + start.getAttemptId() + "/submit")
                .header("Authorization", token(otherStudent))).andExpect(status().isNotFound());
        mvc.perform(post("/api/student/attempts/" + start.getAttemptId() + "/answers")
                .header("Authorization", token(otherStudent)).contentType("application/json")
                .content(json.writeValueAsString(Map.of("questionId", start.getQuestions().get(0).getId(), "selectedOption", "A"))))
                .andExpect(status().isNotFound());
    }

    @Test void studentsCannotReadOthersResults() throws Exception {
        Long id = studentService.startExam(publishedExam()).getAttemptId();
        Long result = studentService.submitExam(id).getId();
        mvc.perform(get("/api/student/results/" + result).header("Authorization", token(otherStudent)))
                .andExpect(status().isNotFound());
    }

    @Test void expiredAttemptRejectsAnswersAndIsGradedWithoutBrowser() {
        StartExamResponse start = studentService.startExam(publishedExam());
        expire(start.getAttemptId());
        assertThatThrownBy(() -> studentService.saveAnswer(start.getAttemptId(), answer(start.getQuestions().get(0).getId(), "A")))
                .isInstanceOf(ExamAlreadySubmittedException.class);
        new ExamExpiryScheduler(attempts, grading).finalizeExpiredAttempts();
        assertThat(attempts.findById(start.getAttemptId()).orElseThrow().getStatus()).isEqualTo(AttemptStatus.COMPLETED);
        assertThat(results.findByAttemptId(start.getAttemptId())).isPresent();
        new ExamExpiryScheduler(attempts, grading).finalizeExpiredAttempts();
        assertThat(results.count()).isEqualTo(1);
    }

    @Test void expiryWorkerDoesNotGradeAnActiveAttempt() {
        Long id = studentService.startExam(publishedExam()).getAttemptId();
        grading.gradeExpiredAttempt(id);
        assertThat(results.count()).isZero();
    }

    @Test void resumingExpiredAttemptReturnsCompletedStatus() {
        Long examId = publishedExam();
        Long id = studentService.startExam(examId).getAttemptId();
        expire(id);
        assertThat(studentService.startExam(examId).isCompleted()).isTrue();
        assertThat(results.count()).isEqualTo(1);
    }

    @Test void studentExamPayloadDoesNotExposeAnswerKey() throws Exception {
        Long id = publishedExam();
        String content = mvc.perform(post("/api/student/exams/" + id + "/start").header("Authorization", token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.deadline").isString())
                .andReturn().getResponse().getContentAsString();
        assertThat(content).doesNotContain("correctOption", "password");
    }

    @Test void resultEndpointsWorkWithoutOpenSessionInView() throws Exception {
        Long id = studentService.startExam(publishedExam()).getAttemptId();
        studentService.submitExam(id);
        mvc.perform(get("/api/student/results").header("Authorization", token(student))).andExpect(status().isOk());
        mvc.perform(get("/api/student/performance").header("Authorization", token(student))).andExpect(status().isOk());
        mvc.perform(get("/api/admin/results").header("Authorization", token(admin))).andExpect(status().isOk());
    }
}
