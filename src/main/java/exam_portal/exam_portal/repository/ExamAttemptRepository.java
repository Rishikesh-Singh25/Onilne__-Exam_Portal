package exam_portal.exam_portal.repository;

import exam_portal.exam_portal.entity.AttemptStatus;
import exam_portal.exam_portal.entity.ExamAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;

import java.util.List;
import java.util.Optional;

public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, Long> {

    // A student's full attempt history.
    List<ExamAttempt> findByStudentId(Long studentId);

    // Used to enforce "students can only view their own attempt" —
    // combine the attempt id with the logged-in student's id.
    Optional<ExamAttempt> findByIdAndStudentId(Long id, Long studentId);

    // Prevents a student from starting the same exam twice while
    // an attempt is still IN_PROGRESS.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ExamAttempt> findByStudentIdAndExamIdAndStatus(
            Long studentId, Long examId, AttemptStatus status);

    // Admin view: all attempts for a given exam.
    List<ExamAttempt> findByExamId(Long examId);

    boolean existsByExamId(Long examId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from ExamAttempt a where a.id = :id")
    Optional<ExamAttempt> findLockedById(Long id);

    @Query("select a.id from ExamAttempt a where a.status = :status and a.deadline <= :now order by a.deadline, a.id")
    List<Long> findExpiredIds(AttemptStatus status, LocalDateTime now, Pageable pageable);
}
