package exam_portal.exam_portal.repository;

import exam_portal.exam_portal.entity.Exam;
import exam_portal.exam_portal.entity.ExamStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface ExamRepository extends JpaRepository<Exam, Long> {

    // Students should only ever see PUBLISHED exams.
    List<Exam> findByStatus(ExamStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Exam e where e.id = :id")
    Optional<Exam> findLockedById(Long id);
}
