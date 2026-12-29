package exam_portal.exam_portal.service.impl;

import exam_portal.exam_portal.dto.ExamRequest;
import exam_portal.exam_portal.dto.ExamResponse;
import exam_portal.exam_portal.entity.Exam;
import exam_portal.exam_portal.entity.ExamStatus;
import exam_portal.exam_portal.exception.ResourceNotFoundException;
import exam_portal.exam_portal.repository.ExamRepository;
import exam_portal.exam_portal.service.ExamService;
import exam_portal.exam_portal.service.ExamEditPolicy;
import exam_portal.exam_portal.repository.QuestionRepository;
import exam_portal.exam_portal.exception.InvalidExamException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExamServiceImpl implements ExamService {

    private final ExamRepository examRepository;
    private final QuestionRepository questionRepository;
    private final ExamEditPolicy editPolicy;

    @Value("${app.jwt.expiration-ms}")
    private long sessionDurationMs;

    @Override
    @Transactional
    public ExamResponse createExam(ExamRequest request) {
        Exam exam = Exam.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .duration(request.getDuration())
                .passingMarks(request.getPassingMarks())
                .totalMarks(0) // no questions yet — recalculated in Phase 8
                .status(ExamStatus.DRAFT)
                .build();

        Exam saved = examRepository.save(exam);
        return toResponse(saved);
    }

    @Override
    public List<ExamResponse> getAllExams() {
        return examRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    public ExamResponse getExamById(Long id) {
        return toResponse(findExamOrThrow(id));
    }

    @Override
    @Transactional
    public ExamResponse updateExam(Long id, ExamRequest request) {
        Exam exam = findLockedExamOrThrow(id);
        editPolicy.requireEditable(exam);

        exam.setTitle(request.getTitle());
        exam.setDescription(request.getDescription());
        exam.setDuration(request.getDuration());
        exam.setPassingMarks(request.getPassingMarks());
        // totalMarks and status are intentionally left untouched here —
        // they're managed by question changes and publish/unpublish only.

        return toResponse(examRepository.save(exam));
    }

    @Override
    @Transactional
    public void deleteExam(Long id) {
        Exam exam = findLockedExamOrThrow(id);
        editPolicy.requireEditable(exam);
        examRepository.delete(exam);
    }

    @Override
    @Transactional
    public ExamResponse publishExam(Long id) {
        Exam exam = findLockedExamOrThrow(id);
        int total = questionRepository.findByExamId(id).stream().mapToInt(q -> q.getMarks()).sum();
        if (total <= 0 || exam.getPassingMarks() > total) {
            throw new InvalidExamException("An exam needs questions and passing marks no greater than its total marks before publishing");
        }
        if (exam.getDuration() * 60000L + 60000L > sessionDurationMs) {
            throw new InvalidExamException("Exam duration must fit the configured login session, with one minute reserved for submission");
        }
        exam.setTotalMarks(total);
        exam.setStatus(ExamStatus.PUBLISHED);
        return toResponse(examRepository.save(exam));
    }

    @Override
    @Transactional
    public ExamResponse unpublishExam(Long id) {
        Exam exam = findLockedExamOrThrow(id);
        exam.setStatus(ExamStatus.DRAFT);
        return toResponse(examRepository.save(exam));
    }

    // ---- helpers ----

    private Exam findLockedExamOrThrow(Long id) {
        return examRepository.findLockedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Exam not found with id: " + id));
    }

    private Exam findExamOrThrow(Long id) {
        return examRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Exam not found with id: " + id));
    }

    private ExamResponse toResponse(Exam exam) {
        return ExamResponse.builder()
                .id(exam.getId())
                .title(exam.getTitle())
                .description(exam.getDescription())
                .duration(exam.getDuration())
                .totalMarks(exam.getTotalMarks())
                .passingMarks(exam.getPassingMarks())
                .status(exam.getStatus())
                .createdAt(exam.getCreatedAt())
                .build();
    }
}
