package modernjava.task.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import modernjava.task.dto.OneTimeTaskRequest;
import modernjava.task.dto.RecurringTaskRequest;
import modernjava.task.dto.TaskResponse;
import modernjava.task.dto.TaskUpdateRequest;
import modernjava.task.service.TaskService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tasks")
@Tag(name = "Задачи", description = "Разовые и повторяющиеся задачи менеджера задач")
public class TaskController {

  private final TaskService service;

  public TaskController(TaskService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(
      summary = "Список задач",
      description = "Без параметров отдаёт все задачи. Фильтры projectId и title взаимоисключающие")
  @ApiResponse(responseCode = "200", description = "Список задач, возможно пустой")
  public List<TaskResponse> list(
      @RequestParam(required = false) Long projectId,
      @RequestParam(required = false) String title) {
    return service.findAll(projectId, title);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Задача по идентификатору")
  @ApiResponse(responseCode = "200", description = "Задача найдена")
  @ApiResponse(responseCode = "404", description = "Задача не найдена")
  public TaskResponse byId(@PathVariable Long id) {
    return service.findById(id);
  }

  @PostMapping("/one-time")
  @Operation(summary = "Создать разовую задачу")
  @ApiResponse(responseCode = "201", description = "Создана, ссылка в заголовке Location")
  @ApiResponse(responseCode = "400", description = "Ошибка валидации")
  @ApiResponse(responseCode = "404", description = "Указанный проект не найден")
  public ResponseEntity<TaskResponse> createOneTime(
      @RequestBody @Valid OneTimeTaskRequest request) {
    return created(service.createOneTime(request));
  }

  @PostMapping("/recurring")
  @Operation(summary = "Создать повторяющуюся задачу")
  @ApiResponse(responseCode = "201", description = "Создана, ссылка в заголовке Location")
  @ApiResponse(responseCode = "400", description = "Ошибка валидации")
  @ApiResponse(responseCode = "404", description = "Указанный проект не найден")
  public ResponseEntity<TaskResponse> createRecurring(
      @RequestBody @Valid RecurringTaskRequest request) {
    return created(service.createRecurring(request));
  }

  @PutMapping("/{id}")
  @Operation(
      summary = "Обновить задачу",
      description = "Вид задачи не меняется: поля чужого подтипа приводят к 400")
  @ApiResponse(responseCode = "200", description = "Задача обновлена")
  @ApiResponse(responseCode = "400", description = "Ошибка валидации или поля чужого подтипа")
  @ApiResponse(responseCode = "404", description = "Задача или проект не найдены")
  public TaskResponse update(@PathVariable Long id, @RequestBody @Valid TaskUpdateRequest request) {
    return service.update(id, request);
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "Удалить задачу")
  @ApiResponse(responseCode = "204", description = "Задача удалена")
  @ApiResponse(responseCode = "404", description = "Задача не найдена")
  public ResponseEntity<Void> delete(@PathVariable Long id) {
    service.delete(id);
    return ResponseEntity.noContent().build();
  }

  private ResponseEntity<TaskResponse> created(TaskResponse task) {
    return ResponseEntity.created(URI.create("/api/v1/tasks/" + task.id())).body(task);
  }
}
