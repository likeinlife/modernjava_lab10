package modernjava.assignment.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import modernjava.assignment.client.TaskClient;
import modernjava.assignment.client.TaskServiceUnavailableException;
import modernjava.assignment.client.TaskView;
import modernjava.assignment.dto.AssignmentRequest;
import modernjava.assignment.dto.AssignmentResponse;
import modernjava.assignment.entity.Assignment;
import modernjava.assignment.entity.AssignmentStatus;
import modernjava.assignment.event.AssignmentCreatedEvent;
import modernjava.assignment.exception.InvalidOperationException;
import modernjava.assignment.exception.MissingTaskException;
import modernjava.assignment.exception.NotFoundException;
import modernjava.assignment.repo.AssignmentRepository;
import modernjava.assignment.repo.ProcessedAssignmentRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AssignmentService {

  private static final Logger log = LoggerFactory.getLogger(AssignmentService.class);

  private final AssignmentRepository assignmentRepository;
  private final AssignmentHistoryWriter historyWriter;
  private final ProcessedAssignmentRequestRepository processedRequests;
  private final TransactionTemplate transactions;
  private final TaskClient taskClient;
  private final ApplicationEventPublisher eventPublisher;

  public AssignmentService(
      AssignmentRepository assignmentRepository,
      AssignmentHistoryWriter historyWriter,
      ProcessedAssignmentRequestRepository processedRequests,
      TransactionTemplate transactions,
      TaskClient taskClient,
      ApplicationEventPublisher eventPublisher) {
    this.assignmentRepository = assignmentRepository;
    this.historyWriter = historyWriter;
    this.processedRequests = processedRequests;
    this.transactions = transactions;
    this.taskClient = taskClient;
    this.eventPublisher = eventPublisher;
  }

  public List<AssignmentResponse> findAll(AssignmentStatus status) {
    List<Assignment> assignments =
        status == null
            ? assignmentRepository.findAll()
            : assignmentRepository.findAllByStatus(status);
    return assignments.stream().map(AssignmentService::toResponse).toList();
  }

  public AssignmentResponse findById(Long id) {
    return assignmentRepository
        .findById(id)
        .map(AssignmentService::toResponse)
        .orElseThrow(
            () -> new NotFoundException("Назначение", id, "a8e1c596-7084-4bc9-980a-2b74c9d4e61a"));
  }

  public record CreationResult(AssignmentResponse assignment, boolean replayed) {}

  public CreationResult create(String key, AssignmentRequest request) {
    if (key == null || key.isBlank() || key.length() > 255) {
      throw new InvalidOperationException(
          "Idempotency-Key должен содержать от 1 до 255 символов",
          "df8992b5-2af1-410e-a313-f4bfc5e2bca7");
    }
    Optional<Assignment> existing = processedRequests.findAssignment(key);
    if (existing.isPresent()) {
      return new CreationResult(toResponse(existing.get()), true);
    }

    Assignment assignment = assignmentFrom(request);
    try {
      TaskView task =
          taskClient
              .findTask(request.taskId())
              .orElseThrow(() -> new MissingTaskException(request.taskId()));
      assignment.markAssigned(task.title(), task.priority());
    } catch (TaskServiceUnavailableException ex) {
      assignment.setStatus(AssignmentStatus.PENDING_TASK_CHECK);
      log.info("Назначение задачи {} принято для отложенной проверки", request.taskId());
    }
    assignment.setCreatedAt(Instant.now());

    try {
      return transactions.execute(tx -> saveNewAssignment(key, assignment));
    } catch (DataIntegrityViolationException ex) {
      // При совпадении ключей второй INSERT ждёт commit первого. Проигравшая транзакция
      // откатила и своё назначение, поэтому читаем результат победителя уже после отката.
      return processedRequests
          .findAssignment(key)
          .map(winner -> new CreationResult(toResponse(winner), true))
          .orElseThrow(() -> ex);
    }
  }

  private CreationResult saveNewAssignment(String key, Assignment assignment) {
    Assignment saved = assignmentRepository.save(assignment);
    processedRequests.record(key, saved.getId());
    publishCreated(saved);
    return new CreationResult(toResponse(saved), false);
  }

  @Transactional
  public AssignmentResponse confirm(Long id) {
    Assignment assignment =
        assignmentRepository
            .findByIdForUpdate(id)
            .orElseThrow(
                () ->
                    new NotFoundException(
                        "Назначение", id, "1480bdab-785f-4d88-8dc5-6407d2ca293f"));
    if (assignment.getStatus() != AssignmentStatus.ASSIGNED) {
      throw new InvalidOperationException(
          "Подтвердить можно только назначение в состоянии ASSIGNED",
          "3e6d2853-5cae-4f25-9cd7-84ea996f8752");
    }
    assignment.setStatus(AssignmentStatus.CONFIRMED);
    historyWriter.recordTransition(assignment);
    return toResponse(assignment);
  }

  private static Assignment assignmentFrom(AssignmentRequest request) {
    Assignment assignment = new Assignment();
    assignment.setTaskId(request.taskId());
    assignment.setInitiator(request.initiator());
    assignment.setAssignee(request.assignee());
    assignment.setAssignmentDate(request.assignmentDate());
    assignment.setPlannedEffort(request.plannedEffort());
    return assignment;
  }

  private void publishCreated(Assignment assignment) {
    eventPublisher.publishEvent(
        new AssignmentCreatedEvent(
            assignment.getId(),
            assignment.getTaskId(),
            assignment.getStatus(),
            assignment.getCreatedAt(),
            Thread.currentThread().getName()));
  }

  private static AssignmentResponse toResponse(Assignment assignment) {
    return new AssignmentResponse(
        assignment.getId(),
        assignment.getTaskId(),
        assignment.getTaskTitle(),
        assignment.getTaskPriority(),
        assignment.getInitiator(),
        assignment.getAssignee(),
        assignment.getAssignmentDate(),
        assignment.getPlannedEffort(),
        assignment.getCreatedAt(),
        assignment.getStatus());
  }
}
