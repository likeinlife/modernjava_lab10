package modernjava.assignment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AssignmentRequest(
    @NotNull(message = "Задача обязательна")
        @Positive(message = "Идентификатор задачи должен быть положительным")
        Long taskId,
    @NotBlank(message = "Инициатор обязателен")
        @Size(max = 120, message = "Не длиннее 120 символов")
        String initiator,
    @NotBlank(message = "Исполнитель обязателен")
        @Size(max = 120, message = "Не длиннее 120 символов")
        String assignee,
    @NotNull(message = "Дата назначения обязательна")
        @PastOrPresent(message = "Дата назначения не может быть в будущем")
        LocalDate assignmentDate,
    @NotNull(message = "Планируемая трудоёмкость обязательна")
        @DecimalMin(value = "0.01", message = "Трудоёмкость должна быть больше нуля")
        @Digits(integer = 6, fraction = 2, message = "Допустимо не более двух знаков после запятой")
        BigDecimal plannedEffort) {}
