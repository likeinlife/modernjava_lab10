package modernjava.task.dto;

import java.time.LocalDate;

public record ProjectResponse(Long id, String name, String owner, LocalDate createdAt) {}
