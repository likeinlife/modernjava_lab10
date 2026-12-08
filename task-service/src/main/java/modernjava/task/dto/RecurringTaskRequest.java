package modernjava.task.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import modernjava.task.entity.Priority;
import modernjava.task.entity.RecurrencePeriod;

public record RecurringTaskRequest(
    @NotBlank(message = "Название обязательно")
        @Size(max = 160, message = "Название не длиннее 160 символов")
        String title,
    @Size(max = 1000, message = "Описание не длиннее 1000 символов") String description,
    @NotNull(message = "Приоритет обязателен") Priority priority,
    LocalDate dueDate,
    Long projectId,
    @NotNull(message = "Период повторения обязателен") RecurrencePeriod recurrencePeriod,
    @Positive(message = "Число повторений должно быть больше нуля")
        @Max(value = 365, message = "Число повторений не больше 365")
        Integer repeatCount,
    @PastOrPresent(message = "Дата последнего запуска не может быть в будущем")
        LocalDate lastRunAt) {}
