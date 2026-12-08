package modernjava.assignment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "assignment_status_history")
public class AssignmentStatusHistory {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // Хранится только идентификатор: запись создаётся отдельной транзакцией после commit.
  @Column(name = "assignment_id", nullable = false)
  private Long assignmentId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private AssignmentStatus status;

  @Column(name = "changed_at", nullable = false)
  private Instant changedAt;
}
