package modernjava.assignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import modernjava.assignment.client.TaskClient;
import modernjava.assignment.client.TaskServiceUnavailableException;
import modernjava.assignment.client.TaskView;
import modernjava.assignment.dto.AssignmentRequest;
import modernjava.assignment.dto.AssignmentResponse;
import modernjava.assignment.entity.AssignmentStatus;
import modernjava.assignment.entity.AssignmentStatusHistory;
import modernjava.assignment.exception.InvalidOperationException;
import modernjava.assignment.repo.AssignmentRepository;
import modernjava.assignment.repo.AssignmentStatusHistoryRepository;
import modernjava.assignment.service.AssignmentService;
import modernjava.assignment.service.PendingAssignmentJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@ActiveProfiles({"integration-test", "sync-notifications"})
@Testcontainers
@Import(AssignmentServiceIT.SynchronousExecutorConfiguration.class)
class AssignmentServiceIT {

  @Container @ServiceConnection
  private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

  @Autowired private AssignmentService assignmentService;

  @Autowired private AssignmentRepository assignmentRepository;

  @Autowired private AssignmentStatusHistoryRepository historyRepository;

  @Autowired private TransactionTemplate transactions;

  @Autowired private PendingAssignmentJob pendingAssignmentJob;

  @Autowired private JdbcTemplate jdbc;

  @MockitoBean private TaskClient taskClient;
  private final Long taskId = 42L;

  @BeforeEach
  void createTask() {
    given(taskClient.findTask(taskId))
        .willReturn(Optional.of(new TaskView(taskId, "Задача", "MEDIUM")));
  }

  @Test
  void savesAndReadsAssignment() {
    AssignmentResponse created =
        assignmentService.create(UUID.randomUUID().toString(), request()).assignment();

    assertThat(assignmentService.findById(created.id()))
        .usingRecursiveComparison()
        .isEqualTo(created);
    awaitHistory(created.id());
  }

  @Test
  void recordsCreationHistoryAfterCommit() {
    AssignmentResponse created =
        assignmentService.create(UUID.randomUUID().toString(), request()).assignment();

    awaitHistory(created.id());
    AssignmentStatusHistory history =
        historyRepository.findAllByAssignmentId(created.id()).getFirst();
    assertThat(history.getStatus()).isEqualTo(AssignmentStatus.ASSIGNED);
    assertThat(history.getChangedAt()).isNotNull();
  }

  @Test
  void rollsBackAssignmentAndDoesNotWriteHistory() {
    long assignmentsBefore = assignmentRepository.count();
    long historyBefore = historyRepository.count();

    transactions.executeWithoutResult(
        transaction -> {
          assignmentService.create("rolled-back", request());
          transaction.setRollbackOnly();
        });

    assertThat(assignmentRepository.count()).isEqualTo(assignmentsBefore);
    assertThat(historyRepository.count()).isEqualTo(historyBefore);
    assertThat(assignmentService.create("rolled-back", request()).replayed()).isFalse();
  }

  @Test
  void confirmingAssignmentMovesStateAndAddsHistory() {
    AssignmentResponse created =
        assignmentService.create(UUID.randomUUID().toString(), request()).assignment();
    awaitHistory(created.id());

    AssignmentResponse confirmed = assignmentService.confirm(created.id());

    assertThat(confirmed.status()).isEqualTo(AssignmentStatus.CONFIRMED);
    assertThat(assignmentService.findAll(AssignmentStatus.ASSIGNED))
        .extracting(AssignmentResponse::id)
        .doesNotContain(created.id());
    assertThat(assignmentService.findAll(AssignmentStatus.CONFIRMED))
        .extracting(AssignmentResponse::id)
        .contains(created.id());
    assertThat(historyRepository.findAllByAssignmentId(created.id()))
        .extracting(AssignmentStatusHistory::getStatus)
        .containsExactly(AssignmentStatus.ASSIGNED, AssignmentStatus.CONFIRMED);
  }

  @Test
  void concurrentConfirmationRecordsOneTransition() {
    Long id = assignmentService.create(UUID.randomUUID().toString(), request()).assignment().id();
    awaitHistory(id);

    try (var executor = Executors.newSingleThreadExecutor()) {
      Future<AssignmentResponse> second =
          transactions.execute(
              transaction -> {
                assignmentService.confirm(id);
                assignmentRepository.flush();
                Integer firstBackend =
                    jdbc.queryForObject("select pg_backend_pid()", Integer.class);
                Future<AssignmentResponse> confirmation =
                    executor.submit(() -> assignmentService.confirm(id));

                // Даём второму запросу дойти до БД до коммита первого.
                await()
                    .atMost(Duration.ofSeconds(5))
                    .until(
                        () ->
                            jdbc.queryForObject(
                                """
                                select exists (
                                  select 1 from pg_stat_activity
                                  where ? = any(pg_blocking_pids(pid))
                                )
                                """,
                                Boolean.class,
                                firstBackend));
                return confirmation;
              });

      assertThatThrownBy(() -> second.get(5, TimeUnit.SECONDS))
          .hasCauseInstanceOf(InvalidOperationException.class);
    }

    assertThat(historyRepository.findAllByAssignmentId(id))
        .extracting(AssignmentStatusHistory::getStatus)
        .containsExactlyInAnyOrder(AssignmentStatus.ASSIGNED, AssignmentStatus.CONFIRMED);
  }

  @Test
  void invalidCatalogReplyDoesNotBlockOtherPendingAssignments() {
    Long brokenId = 70L;
    Long recoveredId = 71L;
    TaskServiceUnavailableException outage =
        new TaskServiceUnavailableException(new IOException("Справочник остановлен"));
    given(taskClient.findTask(brokenId))
        .willThrow(outage)
        .willThrow(new IllegalStateException("Некорректный ответ справочника"));
    given(taskClient.findTask(recoveredId))
        .willThrow(outage)
        .willReturn(Optional.of(new TaskView(recoveredId, "Задача", "LOW")));
    AssignmentResponse broken =
        assignmentService.create("broken-reply", request(brokenId)).assignment();
    AssignmentResponse recovered =
        assignmentService.create("recovered-reply", request(recoveredId)).assignment();

    pendingAssignmentJob.run();

    assertThat(assignmentService.findById(broken.id()).status())
        .isEqualTo(AssignmentStatus.PENDING_TASK_CHECK);
    assertThat(assignmentService.findById(recovered.id()).status())
        .isEqualTo(AssignmentStatus.ASSIGNED);
  }

  private AssignmentRequest request() {
    return request(taskId);
  }

  private AssignmentRequest request(Long taskId) {
    return new AssignmentRequest(
        taskId, "Руководитель", "Исполнитель", LocalDate.now(), new BigDecimal("3.50"));
  }

  private void awaitHistory(Long assignmentId) {
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> assertThat(historyRepository.findAllByAssignmentId(assignmentId)).hasSize(1));
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class SynchronousExecutorConfiguration {

    @Bean("notificationExecutor")
    Executor notificationExecutor() {
      return new SyncTaskExecutor();
    }
  }
}
