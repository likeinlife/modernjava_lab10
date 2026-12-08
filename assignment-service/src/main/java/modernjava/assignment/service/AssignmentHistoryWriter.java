package modernjava.assignment.service;

import java.time.Instant;
import modernjava.assignment.entity.Assignment;
import modernjava.assignment.entity.AssignmentStatus;
import modernjava.assignment.entity.AssignmentStatusHistory;
import modernjava.assignment.event.AssignmentCreatedEvent;
import modernjava.assignment.repo.AssignmentStatusHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssignmentHistoryWriter {

  private final AssignmentStatusHistoryRepository historyRepository;

  public AssignmentHistoryWriter(AssignmentStatusHistoryRepository historyRepository) {
    this.historyRepository = historyRepository;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void recordCreated(AssignmentCreatedEvent event) {
    save(event.assignmentId(), event.status(), event.createdAt());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void recordTransition(Assignment assignment) {
    save(assignment.getId(), assignment.getStatus(), Instant.now());
  }

  private void save(Long assignmentId, AssignmentStatus status, Instant changedAt) {
    AssignmentStatusHistory history = new AssignmentStatusHistory();
    history.setAssignmentId(assignmentId);
    history.setStatus(status);
    history.setChangedAt(changedAt);
    historyRepository.save(history);
  }
}
