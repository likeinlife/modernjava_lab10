package modernjava.task.service;

import java.time.LocalDate;
import java.util.List;
import modernjava.task.dto.OneTimeTaskRequest;
import modernjava.task.dto.RecurringTaskRequest;
import modernjava.task.dto.TaskResponse;
import modernjava.task.dto.TaskUpdateRequest;
import modernjava.task.entity.OneTimeTask;
import modernjava.task.entity.Priority;
import modernjava.task.entity.Project;
import modernjava.task.entity.RecurringTask;
import modernjava.task.entity.Task;
import modernjava.task.exception.InvalidOperationException;
import modernjava.task.exception.NotFoundException;
import modernjava.task.repo.ProjectRepository;
import modernjava.task.repo.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class TaskService {

  private final TaskRepository taskRepository;
  private final ProjectRepository projectRepository;
  private final TaskMapper mapper;

  public TaskService(
      TaskRepository taskRepository, ProjectRepository projectRepository, TaskMapper mapper) {
    this.taskRepository = taskRepository;
    this.projectRepository = projectRepository;
    this.mapper = mapper;
  }

  public List<TaskResponse> findAll(Long projectId, String titleFragment) {
    List<Task> tasks;
    if (projectId != null) {
      tasks = taskRepository.findByProjectId(projectId);
    } else if (titleFragment != null && !titleFragment.isBlank()) {
      tasks = taskRepository.findByTitleContainingIgnoreCase(titleFragment);
    } else {
      tasks = taskRepository.findAll();
    }
    return tasks.stream().map(mapper::toResponse).toList();
  }

  public TaskResponse findById(Long id) {
    return taskRepository
        .findById(id)
        .map(mapper::toResponse)
        .orElseThrow(
            () -> new NotFoundException("Задача", id, "37bc5f92-a2f1-411b-a6ca-acdec423caef"));
  }

  public List<TaskResponse> findByProject(Long projectId) {
    if (!projectRepository.existsById(projectId)) {
      throw new NotFoundException("Проект", projectId, "1cba34cc-5ca9-4db8-9579-f16b0c2e71de");
    }
    return taskRepository.findByProjectId(projectId).stream().map(mapper::toResponse).toList();
  }

  @Transactional
  public TaskResponse createOneTime(OneTimeTaskRequest request) {
    OneTimeTask task = new OneTimeTask();
    applyBase(
        task,
        request.title(),
        request.description(),
        request.priority(),
        request.dueDate(),
        request.projectId());
    task.setCompletedAt(request.completedAt());
    task.setSpentHours(request.spentHours());
    return mapper.toResponse(taskRepository.save(task));
  }

  @Transactional
  public TaskResponse createRecurring(RecurringTaskRequest request) {
    RecurringTask task = new RecurringTask();
    applyBase(
        task,
        request.title(),
        request.description(),
        request.priority(),
        request.dueDate(),
        request.projectId());
    task.setRecurrencePeriod(request.recurrencePeriod());
    task.setRepeatCount(request.repeatCount());
    task.setLastRunAt(request.lastRunAt());
    return mapper.toResponse(taskRepository.save(task));
  }

  @Transactional
  public TaskResponse update(Long id, TaskUpdateRequest request) {
    Task task =
        taskRepository
            .findById(id)
            .orElseThrow(
                () -> new NotFoundException("Задача", id, "b4e59ac6-6f6c-4e86-8132-7fa46584cf90"));
    applyBase(
        task,
        request.title(),
        request.description(),
        request.priority(),
        request.dueDate(),
        request.projectId());
    if (task instanceof OneTimeTask oneTime) {
      rejectForeignFields(
          "разовой",
          "повторяющейся",
          "f1ab6d4c-816e-4888-b551-ffe4d11665a8",
          request.recurrencePeriod(),
          request.repeatCount(),
          request.lastRunAt());
      oneTime.setCompletedAt(request.completedAt());
      oneTime.setSpentHours(request.spentHours());
    } else if (task instanceof RecurringTask recurring) {
      rejectForeignFields(
          "повторяющейся",
          "разовой",
          "8c56d7ab-f2f8-4198-9b01-493c2d310d8f",
          request.completedAt(),
          request.spentHours());
      recurring.setRecurrencePeriod(request.recurrencePeriod());
      recurring.setRepeatCount(request.repeatCount());
      recurring.setLastRunAt(request.lastRunAt());
    }
    return mapper.toResponse(taskRepository.save(task));
  }

  @Transactional
  public void delete(Long id) {
    if (!taskRepository.existsById(id)) {
      throw new NotFoundException("Задача", id, "5a4c795a-6ab2-4fae-ac54-148a1ae7dada");
    }
    taskRepository.deleteById(id);
  }

  // Подтип задачи задаётся при создании и не меняется: поля чужого подтипа — ошибка, а не «молча
  // пропустить»
  private void rejectForeignFields(String actual, String foreign, String uuid, Object... values) {
    for (Object value : values) {
      if (value != null) {
        throw new InvalidOperationException(
            "У " + actual + " задачи нельзя задать поля " + foreign + " задачи", uuid);
      }
    }
  }

  private void applyBase(
      Task task,
      String title,
      String description,
      Priority priority,
      LocalDate dueDate,
      Long projectId) {
    task.setTitle(title);
    task.setDescription(description);
    task.setPriority(priority);
    task.setDueDate(dueDate);
    task.setProject(projectId == null ? null : resolveProject(projectId));
  }

  private Project resolveProject(Long projectId) {
    return projectRepository
        .findById(projectId)
        .orElseThrow(
            () ->
                new NotFoundException("Проект", projectId, "175f10ad-de94-4e24-864d-06768dc6deb3"));
  }
}
