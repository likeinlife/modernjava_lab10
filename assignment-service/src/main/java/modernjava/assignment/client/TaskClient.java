package modernjava.assignment.client;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@Slf4j
public class TaskClient {
  private final RestClient client;

  public TaskClient(RestClient.Builder builder) {
    this.client = builder.build();
  }

  @Retry(name = "catalog", fallbackMethod = "whenCircuitOpen")
  @CircuitBreaker(name = "catalog")
  public Optional<TaskView> findTask(Long id) {
    long started = System.nanoTime();
    try {
      TaskView task = client.get().uri("/api/v1/tasks/{id}", id).retrieve().body(TaskView.class);
      if (task == null || !id.equals(task.id()) || !task.fitsSnapshot()) {
        throw new IllegalStateException("Некорректный ответ справочника задач");
      }
      return Optional.of(task);
    } catch (HttpClientErrorException.NotFound e) {
      return Optional.empty();
    } catch (HttpServerErrorException
        | HttpClientErrorException.TooManyRequests
        | ResourceAccessException e) {
      log.warn(
          "Сбой GET задачи {} через {} мс: {}",
          id,
          TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started),
          e.getMessage());
      throw new TaskServiceUnavailableException(e);
    }
  }

  private Optional<TaskView> whenCircuitOpen(Long id, CallNotPermittedException cause) {
    log.debug("Предохранитель отклонил запрос задачи {}", id);
    throw new TaskServiceUnavailableException(cause);
  }
}
