package modernjava.assignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import modernjava.assignment.client.TaskClient;
import modernjava.assignment.client.TaskView;
import modernjava.assignment.dto.AssignmentRequest;
import modernjava.assignment.dto.AssignmentResponse;
import modernjava.assignment.entity.AssignmentStatus;
import modernjava.assignment.entity.AssignmentStatusHistory;
import modernjava.assignment.repo.AssignmentStatusHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration-test")
@Testcontainers
class AssignmentAsyncIT {

  @Container @ServiceConnection
  private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

  @Autowired private TestRestTemplate restTemplate;

  @Autowired private AssignmentStatusHistoryRepository historyRepository;

  @MockitoBean private TaskClient taskClient;
  private final Long taskId = 42L;

  @BeforeEach
  void createTask() {
    given(taskClient.findTask(taskId))
        .willReturn(Optional.of(new TaskView(taskId, "Задача", "MEDIUM")));
  }

  @Test
  void createsOverHttpAndChecksAsyncHistoryAndActuator() {
    HttpHeaders headers = new HttpHeaders();
    headers.set("Idempotency-Key", "create-over-http");
    ResponseEntity<AssignmentResponse> response =
        restTemplate.postForEntity(
            "/api/v1/assignments", new HttpEntity<>(request(), headers), AssignmentResponse.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    AssignmentResponse created = response.getBody();
    assertThat(created).isNotNull();
    assertThat(Objects.requireNonNull(response.getHeaders().getLocation()).toString())
        .endsWith("/api/v1/assignments/" + created.id());
    assertThat(created.status()).isEqualTo(AssignmentStatus.ASSIGNED);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () ->
                assertThat(historyRepository.findAllByAssignmentId(created.id()))
                    .extracting(AssignmentStatusHistory::getStatus)
                    .containsExactly(AssignmentStatus.ASSIGNED));
    ResponseEntity<String> health = restTemplate.getForEntity("/actuator/health", String.class);
    assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(health.getBody()).contains("\"status\":\"UP\"", "\"db\"");

    ResponseEntity<String> metrics = restTemplate.getForEntity("/actuator/metrics", String.class);
    assertThat(metrics.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(metrics.getBody()).contains("\"names\"");
  }

  private AssignmentRequest request() {
    return new AssignmentRequest(
        taskId, "Руководитель", "Исполнитель", LocalDate.now(), new BigDecimal("3.50"));
  }
}
