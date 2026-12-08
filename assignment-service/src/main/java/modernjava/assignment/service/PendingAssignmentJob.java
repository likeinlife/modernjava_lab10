package modernjava.assignment.service;

import java.util.Optional;
import modernjava.assignment.client.TaskClient;
import modernjava.assignment.client.TaskServiceUnavailableException;
import modernjava.assignment.client.TaskView;
import modernjava.assignment.entity.Assignment;
import modernjava.assignment.entity.AssignmentStatus;
import modernjava.assignment.repo.AssignmentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClientException;

@Component
public class PendingAssignmentJob {

  private static final Logger log = LoggerFactory.getLogger(PendingAssignmentJob.class);

  private final AssignmentRepository assignmentRepository;
  private final TaskClient taskClient;
  private final TransactionTemplate transactions;
  private final AssignmentHistoryWriter historyWriter;

  public PendingAssignmentJob(
      AssignmentRepository assignmentRepository,
      TaskClient taskClient,
      TransactionTemplate transactions,
      AssignmentHistoryWriter historyWriter) {
    this.assignmentRepository = assignmentRepository;
    this.taskClient = taskClient;
    this.transactions = transactions;
    this.historyWriter = historyWriter;
  }

  @Scheduled(fixedDelayString = "${lab.assignment-summary-interval-millis}")
  public void run() {
    verifyPendingAssignments();
    logSummary();
  }

  private void verifyPendingAssignments() {
    for (Assignment pending :
        assignmentRepository.findAllByStatus(AssignmentStatus.PENDING_TASK_CHECK)) {
      Optional<TaskView> task;
      try {
        task = taskClient.findTask(pending.getTaskId());
      } catch (TaskServiceUnavailableException ex) {
        log.debug("Назначение id={} ожидает следующей проверки", pending.getId());
        continue;
      } catch (RestClientException | IllegalStateException ex) {
        log.warn(
            "Не удалось проверить задачу {} для назначения {}: {}",
            pending.getTaskId(),
            pending.getId(),
            ex.getMessage());
        continue;
      }
      transactions.executeWithoutResult(tx -> saveVerificationResult(pending.getId(), task));
    }
  }

  private void saveVerificationResult(Long id, Optional<TaskView> task) {
    // Два экземпляра планировщика могут проверить одну строку. Переход и запись истории
    // выполняет только тот, кто первым заблокировал ещё ожидающее назначение.
    Assignment assignment = assignmentRepository.findByIdForUpdate(id).orElse(null);
    if (assignment == null || assignment.getStatus() != AssignmentStatus.PENDING_TASK_CHECK) {
      return;
    }
    if (task.isPresent()) {
      TaskView verified = task.get();
      assignment.markAssigned(verified.title(), verified.priority());
    } else {
      assignment.setStatus(AssignmentStatus.REJECTED);
    }
    historyWriter.recordTransition(assignment);
    log.info(
        "Проверена задача {} для назначения {}: {}",
        assignment.getTaskId(),
        id,
        assignment.getStatus());
  }

  private void logSummary() {
    long assigned = assignmentRepository.countByStatus(AssignmentStatus.ASSIGNED);
    long confirmed = assignmentRepository.countByStatus(AssignmentStatus.CONFIRMED);
    long cancelled = assignmentRepository.countByStatus(AssignmentStatus.CANCELLED);
    long pending = assignmentRepository.countByStatus(AssignmentStatus.PENDING_TASK_CHECK);
    long rejected = assignmentRepository.countByStatus(AssignmentStatus.REJECTED);
    log.info(
        "Сводка назначений по состояниям: ASSIGNED={}, CONFIRMED={}, CANCELLED={}, PENDING_TASK_CHECK={}, REJECTED={}",
        assigned,
        confirmed,
        cancelled,
        pending,
        rejected);
  }
}
