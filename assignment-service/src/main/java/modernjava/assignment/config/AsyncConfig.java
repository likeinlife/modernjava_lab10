package modernjava.assignment.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfig {

  @Bean("notificationExecutor")
  @Profile("!sync-notifications")
  public Executor notificationExecutor(LabProperties properties) {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(properties.notificationCorePoolSize());
    executor.setMaxPoolSize(properties.notificationCorePoolSize());
    executor.setQueueCapacity(50);
    executor.setThreadNamePrefix("notify-");
    return executor;
  }
}
