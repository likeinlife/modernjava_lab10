package modernjava.task.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import modernjava.task.entity.Priority;
import modernjava.task.entity.RecurrencePeriod;

public record TaskUpdateRequest(
    @NotBlank(message = "Название обязательно")
        @Size(max = 160, message = "Название не длиннее 160 символов")
        String title,
    @Size(max = 1000, message = "Описание не длиннее 1000 символов") String description,
    @NotNull(message = "Приоритет обязателен") Priority priority,
    LocalDate dueDate,
    Long projectId,
    @PastOrPresent(message = "Дата завершения не может быть в будущем") LocalDate completedAt,
    @PositiveOrZero(message = "Потраченные часы не могут быть отрицательными")
        @DecimalMax(value = "1000.0", message = "Потраченные часы не больше 1000")
        Double spentHours,
    RecurrencePeriod recurrencePeriod,
    @Positive(message = "Число повторений должно быть больше нуля")
        @Max(value = 365, message = "Число повторений не больше 365")
        Integer repeatCount,
    @PastOrPresent(message = "Дата последнего запуска не может быть в будущем")
        LocalDate lastRunAt) {}
