package modernjava.assignment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "assignments")
public class Assignment {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "task_id", nullable = false)
  private Long taskId;

  // Снимок фиксирует данные на момент назначения и не обновляется при изменении задачи.
  @Column(name = "task_title", length = 160)
  private String taskTitle;

  @Column(name = "task_priority", length = 16)
  private String taskPriority;

  @Column(nullable = false, length = 120)
  private String initiator;

  @Column(nullable = false, length = 120)
  private String assignee;

  @Column(name = "assignment_date", nullable = false)
  private LocalDate assignmentDate;

  @Column(name = "planned_effort", nullable = false, precision = 8, scale = 2)
  private BigDecimal plannedEffort;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private AssignmentStatus status;

  public void markAssigned(String title, String priority) {
    taskTitle = title;
    taskPriority = priority;
    status = AssignmentStatus.ASSIGNED;
  }
}
