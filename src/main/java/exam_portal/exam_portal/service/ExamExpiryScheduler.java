package exam_portal.exam_portal.service;

import exam_portal.exam_portal.entity.AttemptStatus;
import exam_portal.exam_portal.repository.ExamAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Component
@EnableScheduling
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.exam.scheduling-enabled", havingValue = "true", matchIfMissing = true)
public class ExamExpiryScheduler {
    private static final Logger log = LoggerFactory.getLogger(ExamExpiryScheduler.class);
    private final ExamAttemptRepository attempts;
    private final GradingService grading;

    @Scheduled(fixedDelayString = "${app.exam.expiry-scan-ms:15000}")
    public void finalizeExpiredAttempts() {
        for (Long id : attempts.findExpiredIds(AttemptStatus.IN_PROGRESS,
                LocalDateTime.now(ZoneOffset.UTC), PageRequest.of(0, 250))) {
            try {
                grading.gradeExpiredAttempt(id);
            } catch (Exception ex) {
                log.error("Could not finalize expired attempt {}", id, ex);
            }
        }
    }
}
