package modernjava.assignment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import modernjava.assignment.dto.AssignmentRequest;
import modernjava.assignment.dto.AssignmentResponse;
import modernjava.assignment.entity.AssignmentStatus;
import modernjava.assignment.service.AssignmentService;
import modernjava.assignment.service.AssignmentService.CreationResult;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assignments")
@Tag(name = "Назначения", description = "Операции назначения исполнителей на задачи")
public class AssignmentController {

  private final AssignmentService assignmentService;

  public AssignmentController(AssignmentService assignmentService) {
    this.assignmentService = assignmentService;
  }

  @PostMapping
  @Operation(summary = "Создать назначение задачи")
  @ApiResponse(responseCode = "200", description = "Повтор запроса, назначение уже существует")
  @ApiResponse(responseCode = "201", description = "Создано, ссылка в заголовке Location")
  @ApiResponse(responseCode = "400", description = "Ошибка проверки запроса")
  @ApiResponse(responseCode = "202", description = "Назначение ожидает проверки задачи")
  @ApiResponse(responseCode = "422", description = "Задача отсутствует в справочнике")
  public ResponseEntity<AssignmentResponse> create(
      @RequestHeader("Idempotency-Key") String key, @RequestBody @Valid AssignmentRequest request) {
    CreationResult result = assignmentService.create(key, request);
    AssignmentResponse created = result.assignment();
    HttpStatus status =
        created.status() == AssignmentStatus.PENDING_TASK_CHECK
            ? HttpStatus.ACCEPTED
            : HttpStatus.CREATED;
    return ResponseEntity.status(result.replayed() ? HttpStatus.OK : status)
        .location(URI.create("/api/v1/assignments/" + created.id()))
        .body(created);
  }

  @GetMapping
  @Operation(summary = "Список назначений", description = "Необязательный фильтр по состоянию")
  @ApiResponse(responseCode = "200", description = "Список назначений")
  public List<AssignmentResponse> list(@RequestParam(required = false) AssignmentStatus status) {
    return assignmentService.findAll(status);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Получить назначение")
  public AssignmentResponse get(@PathVariable Long id) {
    return assignmentService.findById(id);
  }

  @PostMapping("/{id}/confirm")
  @Operation(summary = "Подтвердить назначение")
  @ApiResponse(responseCode = "200", description = "Назначение подтверждено")
  @ApiResponse(responseCode = "400", description = "Текущее состояние не допускает подтверждение")
  @ApiResponse(responseCode = "404", description = "Назначение не найдено")
  public AssignmentResponse confirm(@PathVariable Long id) {
    return assignmentService.confirm(id);
  }
}
