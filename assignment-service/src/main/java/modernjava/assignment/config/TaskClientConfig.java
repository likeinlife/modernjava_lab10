package modernjava.assignment.config;

import io.github.resilience4j.retry.RetryRegistry;
import java.net.http.HttpClient;
import lombok.extern.slf4j.Slf4j;
import modernjava.assignment.client.TaskClient;
import modernjava.assignment.client.TaskServiceProperties;
import org.slf4j.MDC;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Slf4j
@Configuration(proxyBeanMethods = false)
class TaskClientConfig {
  @Bean
  TaskClient taskClient(RestClient.Builder builder, TaskServiceProperties properties) {
    HttpClient httpClient =
        HttpClient.newBuilder().connectTimeout(properties.connectTimeout()).build();
    var factory = new JdkClientHttpRequestFactory(httpClient);
    factory.setReadTimeout(properties.readTimeout());

    return new TaskClient(
        builder
            .baseUrl(properties.baseUrl())
            .requestFactory(factory)
            .requestInterceptor(
                (request, body, execution) -> {
                  String id = MDC.get(CorrelationIdFilter.MDC_KEY);
                  if (id != null) {
                    request.getHeaders().set(CorrelationIdFilter.HEADER, id);
                  }
                  return execution.execute(request, body);
                }));
  }

  @Bean
  ApplicationRunner logCatalogRetries(RetryRegistry retries) {
    return args ->
        retries
            .retry("catalog")
            .getEventPublisher()
            .onRetry(
                event ->
                    log.warn(
                        "Повтор {} запроса к справочнику через {} мс",
                        event.getNumberOfRetryAttempts(),
                        event.getWaitInterval().toMillis()));
  }
}
