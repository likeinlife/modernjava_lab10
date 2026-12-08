package modernjava.assignment.event;

import java.time.Instant;
import modernjava.assignment.entity.AssignmentStatus;

public record AssignmentCreatedEvent(
    Long assignmentId,
    Long taskId,
    AssignmentStatus status,
    Instant createdAt,
    String publishingThread) {}
