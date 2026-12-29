package exam_portal.exam_portal;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

class MigrationUpgradeTests {
    private DriverManagerDataSource legacyDatabase() {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:legacy" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE", "sa", "");
        Flyway.configure().dataSource(dataSource).target("1").load().migrate();
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.update("INSERT INTO users (id,name,email,password,role) VALUES (1,'Student','student@example.test','test-only','ROLE_STUDENT')");
        jdbc.update("INSERT INTO exams (id,title,duration,total_marks,passing_marks,status) VALUES (1,'Legacy',20,5,3,'PUBLISHED')");
        jdbc.update("INSERT INTO questions (id,question_text,marks,correct_option,exam_id) VALUES (1,'Question',5,'A',1)");
        jdbc.update("INSERT INTO exam_attempts (id,student_id,exam_id,start_time,status) VALUES (1,1,1,'2026-01-01 10:00:00','IN_PROGRESS')");
        jdbc.update("INSERT INTO answers (attempt_id,question_id,selected_option) VALUES (1,1,'A')");
        jdbc.execute("DROP TABLE flyway_schema_history");
        return dataSource;
    }

    @Test void legacyDatabaseRequiresExplicitBaselineAndKeepsAnswers() {
        var dataSource = legacyDatabase();
        assertThatThrownBy(() -> Flyway.configure().dataSource(dataSource).load().migrate())
                .isInstanceOf(FlywayException.class);
        Flyway.configure().dataSource(dataSource).baselineOnMigrate(true).baselineVersion("1").load().migrate();
        var jdbc = new JdbcTemplate(dataSource);
        assertThat(jdbc.queryForObject("SELECT selected_option FROM answers", String.class)).isEqualTo("A");
        LocalDateTime deadline = jdbc.queryForObject("SELECT deadline FROM exam_attempts",
                (row, index) -> row.getObject(1, LocalDateTime.class));
        assertThat(deadline).isEqualTo(LocalDateTime.parse("2026-01-01T10:20:00"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class)).isEqualTo(1L);
    }

    @Test void duplicateAnswersBlockMigrationInsteadOfBeingDiscarded() {
        var dataSource = legacyDatabase();
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.update("INSERT INTO answers (attempt_id,question_id,selected_option) VALUES (1,1,'B')");
        assertThatThrownBy(() -> Flyway.configure().dataSource(dataSource)
                .baselineOnMigrate(true).baselineVersion("1").load().migrate()).isInstanceOf(FlywayException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM answers", Long.class)).isEqualTo(2L);
    }
}
