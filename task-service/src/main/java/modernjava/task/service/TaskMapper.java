package modernjava.task.service;

import modernjava.task.dto.ProjectResponse;
import modernjava.task.dto.TaskResponse;
import modernjava.task.entity.OneTimeTask;
import modernjava.task.entity.Project;
import modernjava.task.entity.RecurringTask;
import modernjava.task.entity.Task;
import org.springframework.stereotype.Component;

@Component
public class TaskMapper {

  public TaskResponse toResponse(Task task) {
    Project project = task.getProject();
    OneTimeTask oneTime = task instanceof OneTimeTask t ? t : null;
    RecurringTask recurring = task instanceof RecurringTask t ? t : null;
    return new TaskResponse(
        task.getId(),
        oneTime != null ? "ONE_TIME" : "RECURRING",
        task.getTitle(),
        task.getDescription(),
        task.getPriority(),
        task.getDueDate(),
        project != null ? project.getId() : null,
        project != null ? project.getName() : null,
        oneTime != null ? oneTime.getCompletedAt() : null,
        oneTime != null ? oneTime.getSpentHours() : null,
        recurring != null ? recurring.getRecurrencePeriod() : null,
        recurring != null ? recurring.getRepeatCount() : null,
        recurring != null ? recurring.getLastRunAt() : null);
  }

  public ProjectResponse toResponse(Project project) {
    return new ProjectResponse(
        project.getId(), project.getName(), project.getOwner(), project.getCreatedAt());
  }
}
