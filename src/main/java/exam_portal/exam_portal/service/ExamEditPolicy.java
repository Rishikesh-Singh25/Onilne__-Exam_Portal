package exam_portal.exam_portal.service;

import exam_portal.exam_portal.entity.Exam;
import exam_portal.exam_portal.entity.ExamStatus;
import exam_portal.exam_portal.exception.InvalidExamException;
import exam_portal.exam_portal.repository.ExamAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ExamEditPolicy {
    private final ExamAttemptRepository attempts;

    // Call only while holding the exam row lock, also used when starting attempts.
    public void requireEditable(Exam exam) {
        if (exam.getStatus() == ExamStatus.PUBLISHED || attempts.existsByExamId(exam.getId())) {
            throw new InvalidExamException("Only draft exams with no attempts can be edited or deleted. Create a new exam version instead.");
        }
    }
}
