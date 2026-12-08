package modernjava.assignment;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import modernjava.assignment.dto.AssignmentRequest;
import modernjava.assignment.dto.AssignmentResponse;
import modernjava.assignment.entity.AssignmentStatus;
import modernjava.assignment.repo.AssignmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@AutoConfigureTestRestTemplate
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "lab.assignment-summary-interval-millis=200",
      "lab.task-service.read-timeout=500ms",
      "resilience4j.circuitbreaker.instances.catalog.wait-duration-in-open-state=2s"
    })
@ActiveProfiles("integration-test")
@Testcontainers
class CatalogResilienceIT {
  private static final String ASSIGNMENTS = "/api/v1/assignments";
  private static final String TASKS = "/api/v1/tasks/";
  private static final String CORRELATION = "X-Correlation-Id";
  private static final String IDEMPOTENCY = "Idempotency-Key";

  @Container @ServiceConnection
  private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

  @RegisterExtension
  static final WireMockExtension CATALOG =
      WireMockExtension.newInstance().options(options().dynamicPort()).build();

  @Autowired private TestRestTemplate http;
  @Autowired private CircuitBreakerRegistry breakers;
  @Autowired private ThreadPoolTaskScheduler scheduler;
  @Autowired private AssignmentRepository assignments;
  @Autowired private JdbcTemplate jdbc;

  @DynamicPropertySource
  static void catalogUrl(DynamicPropertyRegistry registry) {
    registry.add("lab.task-service.base-url", CATALOG::baseUrl);
  }

  @BeforeEach
  void isolateRequests() {
    // Фоновые проверки запускаем отдельно, чтобы они не попадали в счётчики HTTP-попыток.
    scheduler.stop();
    jdbc.execute("TRUNCATE TABLE assignments CASCADE");
    breakers.circuitBreaker("catalog").reset();
  }

  @Test
  void timesOutBeforeTheFirstSlowCatalogResponse() {
    CATALOG.stubFor(get(TASKS + 10).willReturn(task(10).withFixedDelay(6000)));

    long start = System.nanoTime();
    var response = create(10, "slow");
    Duration elapsed = Duration.ofNanos(System.nanoTime() - start);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(body(response).status()).isEqualTo(AssignmentStatus.PENDING_TASK_CHECK);
    assertThat(elapsed).isLessThan(Duration.ofSeconds(5));
    await().atMost(Duration.ofSeconds(7)).untilAsserted(() -> verifyGets(10, 3));
  }

  @Test
  void acceptsPendingAssignmentAfterExactlyThreeServerErrors() {
    CATALOG.stubFor(get(TASKS + 20).willReturn(aResponse().withStatus(500)));

    var response = create(20, "outage");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    var pending = body(response);
    assertThat(pending.status()).isEqualTo(AssignmentStatus.PENDING_TASK_CHECK);
    assertThat(pending.taskTitle()).isNull();
    assertThat(pending.taskPriority()).isNull();
    assertThat(response.getHeaders().getLocation()).hasToString(ASSIGNMENTS + "/" + pending.id());
    assertThat(read(pending.id()).status()).isEqualTo(AssignmentStatus.PENDING_TASK_CHECK);
    verifyGets(20, 3);
  }

  @Test
  void returns422ForMissingTaskWithoutRetryingOrSaving() {
    CATALOG.stubFor(get(TASKS + 30).willReturn(aResponse().withStatus(404)));

    var response = http.postForEntity(ASSIGNMENTS, request(30, "missing"), String.class);

    assertThat(response.getStatusCode().value()).isEqualTo(422);
    verifyGets(30, 1);
    assertThat(assignments.count()).isZero();
  }

  @Test
  void defersRateLimitedLookupWithoutRetrying() {
    CATALOG.stubFor(get(TASKS + 31).willReturn(aResponse().withStatus(429)));

    var response = create(31, "rate-limited");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(body(response).status()).isEqualTo(AssignmentStatus.PENDING_TASK_CHECK);
    verifyGets(31, 1);
  }

  @Test
  void opensBreakerThenReconcilesPendingAssignmentsAfterRecovery() {
    CATALOG.stubFor(get(TASKS + 40).willReturn(aResponse().withStatus(500)));
    CATALOG.stubFor(get(TASKS + 41).willReturn(aResponse().withStatus(500)));
    var first = create(40, "first");
    var second = create(41, "second");
    CircuitBreaker breaker = breakers.circuitBreaker("catalog");
    assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    assertThat(second.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    var skipped = create(42, "while-open");
    assertThat(skipped.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
    verifyGets(40, 3);
    verifyGets(41, 3);
    verifyGets(42, 0);
    var health = http.getForEntity("/actuator/health", String.class);
    assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(health.getBody()).contains("\"status\":\"UP\"");

    CATALOG.stubFor(get(TASKS + 40).willReturn(task(40)));
    CATALOG.stubFor(get(TASKS + 41).willReturn(task(41)));
    CATALOG.stubFor(get(TASKS + 42).willReturn(aResponse().withStatus(404)));
    await()
        .atMost(Duration.ofSeconds(8))
        .until(() -> breaker.getState() == CircuitBreaker.State.HALF_OPEN);
    scheduler.start();
    try {
      await()
          .atMost(Duration.ofSeconds(10))
          .untilAsserted(
              () -> {
                var resolved = read(body(first).id());
                assertThat(resolved.status()).isEqualTo(AssignmentStatus.ASSIGNED);
                assertThat(resolved.taskTitle()).isEqualTo("Задача 40");
                assertThat(resolved.taskPriority()).isEqualTo("MEDIUM");
                assertThat(read(body(second).id()).status()).isEqualTo(AssignmentStatus.ASSIGNED);
                assertThat(read(body(skipped).id()).status()).isEqualTo(AssignmentStatus.REJECTED);
              });
    } finally {
      scheduler.stop();
    }
    assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    var events = http.getForEntity("/actuator/circuitbreakerevents", String.class);
    assertThat(events.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(events.getBody())
        .containsSubsequence(
            "State transition from CLOSED to OPEN",
            "State transition from OPEN to HALF_OPEN",
            "State transition from HALF_OPEN to CLOSED");
  }

  @Test
  void repeatsPostWithoutCreatingAnotherAssignmentOrCallingCatalog() {
    CATALOG.stubFor(get(TASKS + 50).willReturn(task(50)));

    var first = create(50, "same-key");
    var replay = create(50, "same-key");

    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(body(replay).id()).isEqualTo(body(first).id());
    assertThat(replay.getHeaders().getLocation()).isEqualTo(first.getHeaders().getLocation());
    assertThat(assignments.count()).isOne();
    verifyGets(50, 1);
    String generated = first.getHeaders().getFirst(CORRELATION);
    assertThat(generated).isNotBlank();
    CATALOG.verify(
        1, getRequestedFor(urlEqualTo(TASKS + 50)).withHeader(CORRELATION, equalTo(generated)));
  }

  @Test
  void concurrentPostsWithSameKeyCommitOneAssignment() throws Exception {
    CATALOG.stubFor(get(TASKS + 60).willReturn(task(60).withFixedDelay(150)));
    CyclicBarrier start = new CyclicBarrier(2);
    Callable<ResponseEntity<AssignmentResponse>> post =
        () -> {
          start.await(5, TimeUnit.SECONDS);
          return create(60, "concurrent");
        };

    try (var pool = Executors.newFixedThreadPool(2)) {
      var left = pool.submit(post);
      var right = pool.submit(post);
      var first = left.get(10, TimeUnit.SECONDS);
      var second = right.get(10, TimeUnit.SECONDS);
      assertThat(List.of(first.getStatusCode(), second.getStatusCode()))
          .containsExactlyInAnyOrder(HttpStatus.CREATED, HttpStatus.OK);
      assertThat(body(first).id()).isEqualTo(body(second).id());
      assertThat(first.getHeaders().getLocation()).isEqualTo(second.getHeaders().getLocation());
    }
    assertThat(assignments.count()).isOne();
  }

  @Test
  void forwardsTheIncomingCorrelationIdAcrossRetries() {
    String path = TASKS + 70;
    CATALOG.stubFor(
        get(path)
            .inScenario("recovery")
            .whenScenarioStateIs(Scenario.STARTED)
            .willReturn(aResponse().withStatus(503))
            .willSetStateTo("available"));
    CATALOG.stubFor(
        get(path).inScenario("recovery").whenScenarioStateIs("available").willReturn(task(70)));
    var original = request(70, "recovered");
    HttpHeaders headers = new HttpHeaders();
    headers.putAll(original.getHeaders());
    headers.set(CORRELATION, "test-correlation-70");

    var response =
        http.postForEntity(
            ASSIGNMENTS, new HttpEntity<>(original.getBody(), headers), AssignmentResponse.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(response.getHeaders().getFirst(CORRELATION)).isEqualTo("test-correlation-70");
    CATALOG.verify(
        2,
        getRequestedFor(urlEqualTo(path)).withHeader(CORRELATION, equalTo("test-correlation-70")));
  }

  private static ResponseDefinitionBuilder task(long id) {
    return okJson(
        """
        {"id":%d,"title":"Задача %d","priority":"MEDIUM"}"""
            .formatted(id, id));
  }

  private static void verifyGets(long taskId, int count) {
    CATALOG.verify(count, getRequestedFor(urlEqualTo(TASKS + taskId)));
  }

  private static HttpEntity<AssignmentRequest> request(long taskId, String key) {
    HttpHeaders headers = new HttpHeaders();
    headers.set(IDEMPOTENCY, key);
    return new HttpEntity<>(
        new AssignmentRequest(
            taskId, "Руководитель", "Исполнитель", LocalDate.now(), BigDecimal.ONE),
        headers);
  }

  private ResponseEntity<AssignmentResponse> create(long taskId, String key) {
    return http.postForEntity(ASSIGNMENTS, request(taskId, key), AssignmentResponse.class);
  }

  private AssignmentResponse read(long assignmentId) {
    return body(http.getForEntity(ASSIGNMENTS + "/" + assignmentId, AssignmentResponse.class));
  }

  private static AssignmentResponse body(ResponseEntity<AssignmentResponse> response) {
    return Objects.requireNonNull(response.getBody());
  }
}
