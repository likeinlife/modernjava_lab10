package modernjava.assignment.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TaskClientTest {
  private MockRestServiceServer server;
  private TaskClient client;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://tasks");
    server = MockRestServiceServer.bindTo(builder).build();
    client = new TaskClient(builder);
  }

  @Test
  void readsTaskAndIgnoresAdditionalFields() {
    server
        .expect(requestTo("http://tasks/api/v1/tasks/42"))
        .andRespond(
            withSuccess(
                "{\"id\":42,\"title\":\"Задача\",\"priority\":\"HIGH\",\"newField\":true}",
                MediaType.APPLICATION_JSON));
    assertThat(client.findTask(42L)).contains(new TaskView(42L, "Задача", "HIGH"));
    server.verify();
  }

  @Test
  void returnsEmptyWhenTaskDoesNotExist() {
    server.expect(requestTo("http://tasks/api/v1/tasks/42")).andRespond(withResourceNotFound());
    assertThat(client.findTask(42L)).isEmpty();
    server.verify();
  }

  @Test
  void reportsServerFailureAsUnavailable() {
    server.expect(requestTo("http://tasks/api/v1/tasks/42")).andRespond(withServerError());
    assertThatThrownBy(() -> client.findTask(42L))
        .isInstanceOf(TaskServiceUnavailableException.class);
    server.verify();
  }

  @Test
  void reportsRateLimitAsUnavailable() {
    server
        .expect(requestTo("http://tasks/api/v1/tasks/42"))
        .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
    assertThatThrownBy(() -> client.findTask(42L))
        .isInstanceOf(TaskServiceUnavailableException.class);
    server.verify();
  }

  @Test
  void doesNotTranslateOtherClientErrorsToUnavailable() {
    server.expect(requestTo("http://tasks/api/v1/tasks/42")).andRespond(withBadRequest());
    assertThatThrownBy(() -> client.findTask(42L))
        .isInstanceOf(org.springframework.web.client.HttpClientErrorException.BadRequest.class);
    server.verify();
  }
}
