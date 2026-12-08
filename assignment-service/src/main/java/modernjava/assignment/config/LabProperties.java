package modernjava.assignment.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "lab")
@Validated
public record LabProperties(
    @NotBlank(message = "Канал уведомлений не должен быть пустым") String notificationChannel,
    @Positive(message = "Размер пула уведомлений должен быть положительным")
        int notificationCorePoolSize,
    @Positive(message = "Интервал сводки должен быть положительным")
        long assignmentSummaryIntervalMillis) {}
