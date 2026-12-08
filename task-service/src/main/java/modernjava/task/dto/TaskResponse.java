package modernjava.task.dto;

import java.time.LocalDate;
import modernjava.task.entity.Priority;
import modernjava.task.entity.RecurrencePeriod;

public record TaskResponse(
    Long id,
    String kind,
    String title,
    String description,
    Priority priority,
    LocalDate dueDate,
    Long projectId,
    String projectName,
    LocalDate completedAt,
    Double spentHours,
    RecurrencePeriod recurrencePeriod,
    Integer repeatCount,
    LocalDate lastRunAt) {}
