package modernjava.assignment.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import modernjava.assignment.entity.AssignmentStatus;

public record AssignmentResponse(
    Long id,
    Long taskId,
    String taskTitle,
    String taskPriority,
    String initiator,
    String assignee,
    LocalDate assignmentDate,
    BigDecimal plannedEffort,
    Instant createdAt,
    AssignmentStatus status) {}
