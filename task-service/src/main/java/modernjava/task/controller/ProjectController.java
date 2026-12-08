package modernjava.task.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import modernjava.task.dto.ProjectRequest;
import modernjava.task.dto.ProjectResponse;
import modernjava.task.dto.TaskResponse;
import modernjava.task.service.ProjectService;
import modernjava.task.service.TaskService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "Проекты", description = "Проекты и их задачи")
public class ProjectController {

  private final ProjectService projectService;
  private final TaskService taskService;

  public ProjectController(ProjectService projectService, TaskService taskService) {
    this.projectService = projectService;
    this.taskService = taskService;
  }

  @GetMapping
  @Operation(summary = "Список проектов", description = "Необязательный фильтр по владельцу")
  @ApiResponse(responseCode = "200", description = "Список проектов, возможно пустой")
  public List<ProjectResponse> list(@RequestParam(required = false) String owner) {
    return projectService.findAll(owner);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Проект по идентификатору")
  @ApiResponse(responseCode = "200", description = "Проект найден")
  @ApiResponse(responseCode = "404", description = "Проект не найден")
  public ProjectResponse byId(@PathVariable Long id) {
    return projectService.findById(id);
  }

  @GetMapping("/{id}/tasks")
  @Operation(summary = "Задачи проекта")
  @ApiResponse(responseCode = "200", description = "Задачи проекта, возможно пустой список")
  @ApiResponse(responseCode = "404", description = "Проект не найден")
  public List<TaskResponse> tasks(@PathVariable Long id) {
    return taskService.findByProject(id);
  }

  @PostMapping
  @Operation(
      summary = "Создать проект",
      description = "Название проекта уникально, повтор даёт 409")
  @ApiResponse(responseCode = "201", description = "Создан, ссылка в заголовке Location")
  @ApiResponse(responseCode = "400", description = "Ошибка валидации")
  @ApiResponse(responseCode = "409", description = "Проект с таким названием уже есть")
  public ResponseEntity<ProjectResponse> create(@RequestBody @Valid ProjectRequest request) {
    ProjectResponse saved = projectService.create(request);
    return ResponseEntity.created(URI.create("/api/v1/projects/" + saved.id())).body(saved);
  }

  @DeleteMapping("/{id}")
  @Operation(
      summary = "Удалить проект",
      description = "Задачи проекта удаляются каскадно вместе с ним")
  @ApiResponse(responseCode = "204", description = "Проект удалён")
  @ApiResponse(responseCode = "404", description = "Проект не найден")
  public ResponseEntity<Void> delete(@PathVariable Long id) {
    projectService.delete(id);
    return ResponseEntity.noContent().build();
  }
}
