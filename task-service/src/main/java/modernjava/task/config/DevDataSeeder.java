package modernjava.task.config;

import java.time.LocalDate;
import java.util.List;
import modernjava.task.entity.OneTimeTask;
import modernjava.task.entity.Priority;
import modernjava.task.entity.Project;
import modernjava.task.entity.RecurrencePeriod;
import modernjava.task.entity.RecurringTask;
import modernjava.task.entity.Task;
import modernjava.task.repo.ProjectRepository;
import modernjava.task.repo.TaskRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("dev | seed")
public class DevDataSeeder implements CommandLineRunner {

  private final ProjectRepository projectRepository;
  private final TaskRepository taskRepository;

  public DevDataSeeder(ProjectRepository projectRepository, TaskRepository taskRepository) {
    this.projectRepository = projectRepository;
    this.taskRepository = taskRepository;
  }

  @Override
  @Transactional
  public void run(String... args) {
    if (projectRepository.count() > 0) {
      return;
    }

    Project redesign = project("Редизайн сайта", "Ванечкин К.", LocalDate.of(2026, 1, 15));
    Project mobile = project("Мобильное приложение", "Иванова М.", LocalDate.of(2026, 2, 1));
    Project infra = project("Инфраструктура", "Петров С.", LocalDate.of(2026, 3, 10));
    projectRepository.saveAll(List.of(redesign, mobile, infra));

    taskRepository.saveAll(
        List.of(
            oneTime(
                "Сверстать главную",
                "HTML и CSS новой главной страницы",
                Priority.HIGH,
                LocalDate.of(2026, 4, 1),
                redesign,
                LocalDate.of(2026, 3, 28),
                16.5),
            oneTime(
                "Согласовать макеты",
                "Финальная встреча с заказчиком",
                Priority.CRITICAL,
                LocalDate.of(2026, 3, 20),
                redesign,
                null,
                4.0),
            recurring(
                "Синхронизация по дизайну",
                "Еженедельный созвон команды",
                Priority.MEDIUM,
                LocalDate.of(2026, 4, 30),
                redesign,
                RecurrencePeriod.WEEKLY,
                12,
                LocalDate.of(2026, 3, 24)),
            oneTime(
                "Настроить push-уведомления",
                "Интеграция с FCM",
                Priority.HIGH,
                LocalDate.of(2026, 5, 12),
                mobile,
                null,
                null),
            oneTime(
                "Опубликовать бета-версию",
                "Сборка в TestFlight",
                Priority.MEDIUM,
                LocalDate.of(2026, 5, 30),
                mobile,
                null,
                8.0),
            recurring(
                "Прогон регрессионных тестов",
                "Автотесты перед релизом",
                Priority.HIGH,
                LocalDate.of(2026, 6, 1),
                mobile,
                RecurrencePeriod.DAILY,
                60,
                LocalDate.of(2026, 3, 25)),
            recurring(
                "Отчёт по крашам",
                "Выгрузка статистики из Crashlytics",
                Priority.LOW,
                LocalDate.of(2026, 6, 15),
                mobile,
                RecurrencePeriod.MONTHLY,
                6,
                null),
            oneTime(
                "Миграция на PostgreSQL 16",
                "Обновление кластера БД",
                Priority.CRITICAL,
                LocalDate.of(2026, 4, 5),
                infra,
                LocalDate.of(2026, 4, 4),
                24.0),
            recurring(
                "Резервное копирование",
                "Ночной бэкап баз данных",
                Priority.CRITICAL,
                LocalDate.of(2026, 12, 31),
                infra,
                RecurrencePeriod.DAILY,
                365,
                LocalDate.of(2026, 3, 26)),
            recurring(
                "Ротация сертификатов",
                "Обновление TLS-сертификатов",
                Priority.MEDIUM,
                LocalDate.of(2026, 9, 1),
                infra,
                RecurrencePeriod.YEARLY,
                3,
                LocalDate.of(2025, 9, 1)),
            oneTime(
                "Разобрать техдолг логирования",
                "Перевести сервисы на структурные логи",
                Priority.LOW,
                LocalDate.of(2026, 7, 1),
                infra,
                null,
                null),
            oneTime(
                "Задача без проекта",
                "Входящая задача из бэклога",
                Priority.LOW,
                LocalDate.of(2026, 8, 1),
                null,
                null,
                null)));
  }

  private Project project(String name, String owner, LocalDate createdAt) {
    Project project = new Project();
    project.setName(name);
    project.setOwner(owner);
    project.setCreatedAt(createdAt);
    return project;
  }

  private OneTimeTask oneTime(
      String title,
      String description,
      Priority priority,
      LocalDate dueDate,
      Project project,
      LocalDate completedAt,
      Double spentHours) {
    OneTimeTask task = new OneTimeTask();
    base(task, title, description, priority, dueDate, project);
    task.setCompletedAt(completedAt);
    task.setSpentHours(spentHours);
    return task;
  }

  private RecurringTask recurring(
      String title,
      String description,
      Priority priority,
      LocalDate dueDate,
      Project project,
      RecurrencePeriod period,
      Integer repeatCount,
      LocalDate lastRunAt) {
    RecurringTask task = new RecurringTask();
    base(task, title, description, priority, dueDate, project);
    task.setRecurrencePeriod(period);
    task.setRepeatCount(repeatCount);
    task.setLastRunAt(lastRunAt);
    return task;
  }

  private void base(
      Task task,
      String title,
      String description,
      Priority priority,
      LocalDate dueDate,
      Project project) {
    task.setTitle(title);
    task.setDescription(description);
    task.setPriority(priority);
    task.setDueDate(dueDate);
    task.setProject(project);
  }
}
