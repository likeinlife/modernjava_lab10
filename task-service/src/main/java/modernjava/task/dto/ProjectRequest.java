package modernjava.task.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ProjectRequest(
    @NotBlank(message = "Название проекта обязательно")
        @Size(max = 120, message = "Название не длиннее 120 символов")
        String name,
    @NotBlank(message = "Владелец обязателен")
        @Size(max = 120, message = "Имя владельца не длиннее 120 символов")
        String owner,
    @PastOrPresent(message = "Дата создания не может быть в будущем") LocalDate createdAt) {}
