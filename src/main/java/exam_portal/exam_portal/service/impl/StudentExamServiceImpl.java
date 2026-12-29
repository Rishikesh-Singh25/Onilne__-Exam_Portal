package exam_portal.exam_portal.service.impl;

import exam_portal.exam_portal.dto.*;
import exam_portal.exam_portal.entity.*;
import exam_portal.exam_portal.exception.ExamAlreadySubmittedException;
import exam_portal.exam_portal.exception.InvalidExamException;
import exam_portal.exam_portal.exception.ResourceNotFoundException;
import exam_portal.exam_portal.repository.*;
import exam_portal.exam_portal.security.CurrentUserProvider;
import exam_portal.exam_portal.security.JwtUtil;
import exam_portal.exam_portal.service.ExamTimerService;
import exam_portal.exam_portal.service.GradingService;
import exam_portal.exam_portal.service.StudentExamService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StudentExamServiceImpl implements StudentExamService {

    private final ExamRepository examRepository;
    private final QuestionRepository questionRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final AnswerRepository answerRepository;
    private final ResultRepository resultRepository;
    private final CurrentUserProvider currentUserProvider;
    private final GradingService gradingService;
    private final ExamTimerService examTimerService;
    private final JwtUtil jwtUtil;

    @Override
    public List<ExamDetailResponse> getAvailableExams() {
        return examRepository.findByStatus(ExamStatus.PUBLISHED)
                .stream()
                .map(this::toExamDetailResponse)
                .toList();
    }

    @Override
    public ExamDetailResponse getExamDetail(Long examId) {
        Exam exam = findPublishedExamOrThrow(examId);
        return toExamDetailResponse(exam);
    }

    @Override
    @Transactional
    public StartExamResponse startExam(Long examId) {
        User student = currentUserProvider.getCurrentUser();
        Exam exam = examRepository.findLockedById(examId)
                .filter(e -> e.getStatus() == ExamStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Exam not found or not available"));
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(java.time.temporal.ChronoUnit.MICROS);

        ExamAttempt attempt = examAttemptRepository
                .findByStudentIdAndExamIdAndStatus(student.getId(), examId, AttemptStatus.IN_PROGRESS)
                .orElseGet(() -> examAttemptRepository.save(
                        ExamAttempt.builder()
                                .student(student)
                                .exam(exam)
                                .startTime(now)
                                .deadline(now.plusMinutes(exam.getDuration()))
                                .status(AttemptStatus.IN_PROGRESS)
                                .build()
                ));

        if (examTimerService.isTimeExpired(attempt)) gradingService.gradeAttempt(attempt);
        Map<Long, String> savedAnswers = answerRepository.findByAttemptId(attempt.getId()).stream()
                .collect(Collectors.toMap(a -> a.getQuestion().getId(), Answer::getSelectedOption));

        List<QuestionStudentResponse> questions = questionRepository.findByExamId(examId)
                .stream()
                .map(this::toStudentQuestionResponse)
                .toList();

        return StartExamResponse.builder()
                .attemptId(attempt.getId())
                .examId(exam.getId())
                .examTitle(exam.getTitle())
                .startTime(attempt.getStartTime())
                .durationInMinutes(exam.getDuration())
                .questions(questions)
                .savedAnswers(savedAnswers)
                .deadline(attempt.getDeadline().toInstant(ZoneOffset.UTC))
                .serverTime(Instant.now())
                .completed(attempt.getStatus() == AttemptStatus.COMPLETED)
                .accessToken(jwtUtil.generateToken(student.getEmail(), student.getRole().name(), student.getId()))
                .build();
    }

    @Override
    @Transactional
    public void saveAnswer(Long attemptId, AnswerRequest request) {
        User student = currentUserProvider.getCurrentUser();

        ExamAttempt attempt = examAttemptRepository.findLockedById(attemptId)
                .filter(a -> a.getStudent().getId().equals(student.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Attempt not found with id: " + attemptId));

        if (attempt.getStatus() == AttemptStatus.COMPLETED) {
            throw new ExamAlreadySubmittedException(
                    "This exam attempt has already been submitted; answers can no longer be changed");
        }

        // The expiry worker grades saved answers independently of browser connectivity.
        if (examTimerService.isTimeExpired(attempt)) {
            throw new ExamAlreadySubmittedException(
                    "Time is up for this exam attempt; no further answers can be saved. Please submit.");
        }

        Question question = questionRepository.findById(request.getQuestionId())
                .orElseThrow(() -> new ResourceNotFoundException("Question not found with id: " + request.getQuestionId()));

        if (!question.getExam().getId().equals(attempt.getExam().getId())) {
            throw new InvalidExamException("This question does not belong to the exam being attempted");
        }

        Answer answer = answerRepository.findByAttemptIdAndQuestionId(attemptId, request.getQuestionId())
                .orElseGet(() -> Answer.builder().attempt(attempt).question(question).build());

        String selected = request.getSelectedOption().toUpperCase(Locale.ROOT);
        if (question.getOptions().stream().noneMatch(o -> o.getOptionLabel().equals(selected))) {
            throw new InvalidExamException("Selected option does not belong to this question");
        }
        answer.setSelectedOption(selected);
        answerRepository.save(answer);
    }

    @Override
    @Transactional
    public ResultResponse submitExam(Long attemptId) {
        User student = currentUserProvider.getCurrentUser();

        ExamAttempt attempt = examAttemptRepository.findLockedById(attemptId)
                .filter(a -> a.getStudent().getId().equals(student.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Attempt not found with id: " + attemptId));

        // Submission is idempotent; retries and the expiry worker return the same result.
        Result result = gradingService.gradeAttempt(attempt);
        return toResultResponse(result, attempt.getExam().getTitle());
    }

    @Override
    public List<ResultResponse> getMyResults() {
        User student = currentUserProvider.getCurrentUser();
        return resultRepository.findByAttempt_Student_Id(student.getId())
                .stream()
                .map(r -> toResultResponse(r, r.getAttempt().getExam().getTitle()))
                .toList();
    }

    @Override
    public ResultResponse getMyResultById(Long resultId) {
        User student = currentUserProvider.getCurrentUser();
        Result result = resultRepository.findByIdAndAttempt_Student_Id(resultId, student.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Result not found with id: " + resultId));
        return toResultResponse(result, result.getAttempt().getExam().getTitle());
    }

    @Override
    public PerformanceResponse getMyPerformance() {
        User student = currentUserProvider.getCurrentUser();
        List<Result> results = resultRepository.findByAttempt_Student_Id(student.getId());

        List<ResultResponse> resultResponses = results.stream()
                .map(r -> toResultResponse(r, r.getAttempt().getExam().getTitle()))
                .toList();

        int totalPassed = (int) results.stream().filter(r -> r.getResultStatus() == ResultStatus.PASS).count();
        int totalFailed = results.size() - totalPassed;

        double averagePercentage = results.stream()
                .mapToDouble(Result::getPercentage)
                .average()
                .orElse(0.0);

        double bestPercentage = results.stream()
                .mapToDouble(Result::getPercentage)
                .max()
                .orElse(0.0);

        return PerformanceResponse.builder()
                .totalExamsAttempted(results.size())
                .totalPassed(totalPassed)
                .totalFailed(totalFailed)
                .averagePercentage(Math.round(averagePercentage * 100.0) / 100.0)
                .bestPercentage(Math.round(bestPercentage * 100.0) / 100.0)
                .results(resultResponses)
                .build();
    }

    // ---- helpers ----

    private Exam findPublishedExamOrThrow(Long examId) {
        return examRepository.findById(examId)
                .filter(exam -> exam.getStatus() == ExamStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Exam not found or not available: " + examId));
    }

    private ExamDetailResponse toExamDetailResponse(Exam exam) {
        int questionCount = (int) questionRepository.countByExamId(exam.getId());

        return ExamDetailResponse.builder()
                .id(exam.getId())
                .title(exam.getTitle())
                .description(exam.getDescription())
                .duration(exam.getDuration())
                .numberOfQuestions(questionCount)
                .totalMarks(exam.getTotalMarks())
                .passingMarks(exam.getPassingMarks())
                .build();
    }

    private QuestionStudentResponse toStudentQuestionResponse(Question question) {
        List<OptionResponse> options = question.getOptions().stream()
                .map(o -> OptionResponse.builder()
                        .id(o.getId())
                        .optionLabel(o.getOptionLabel())
                        .optionText(o.getOptionText())
                        .build())
                .toList();

        return QuestionStudentResponse.builder()
                .id(question.getId())
                .questionText(question.getQuestionText())
                .marks(question.getMarks())
                .options(options)
                .build();
    }

    private ResultResponse toResultResponse(Result result, String examTitle) {
        return ResultResponse.builder()
                .id(result.getId())
                .attemptId(result.getAttempt().getId())
                .examTitle(examTitle)
                .totalQuestions(result.getTotalQuestions())
                .correctAnswers(result.getCorrectAnswers())
                .wrongAnswers(result.getWrongAnswers())
                .totalMarks(result.getTotalMarks())
                .marksObtained(result.getMarksObtained())
                .percentage(result.getPercentage())
                .resultStatus(result.getResultStatus())
                .createdAt(result.getCreatedAt())
                .build();
    }
}
