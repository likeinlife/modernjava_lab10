package modernjava.assignment;

import static org.assertj.core.api.Assertions.assertThat;

import modernjava.assignment.config.LabProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;

class LabPropertiesTest {

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  ConfigurationPropertiesAutoConfiguration.class,
                  ValidationAutoConfiguration.class))
          .withUserConfiguration(PropertiesConfiguration.class)
          .withPropertyValues(
              "lab.notification-channel=log",
              "lab.notification-core-pool-size=0",
              "lab.assignment-summary-interval-millis=60000");

  @Test
  void rejectsInvalidPoolSizeDuringConfigurationBinding() {
    contextRunner.run(
        context -> {
          assertThat(context).hasFailed();
          assertThat(context.getStartupFailure())
              .hasRootCauseInstanceOf(BindValidationException.class)
              .hasStackTraceContaining("Размер пула уведомлений должен быть положительным");
        });
  }

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(LabProperties.class)
  static class PropertiesConfiguration {}
}
