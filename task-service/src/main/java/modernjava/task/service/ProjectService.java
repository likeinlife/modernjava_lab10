package modernjava.task.service;

import java.time.LocalDate;
import java.util.List;
import modernjava.task.dto.ProjectRequest;
import modernjava.task.dto.ProjectResponse;
import modernjava.task.entity.Project;
import modernjava.task.exception.ConflictException;
import modernjava.task.exception.NotFoundException;
import modernjava.task.repo.ProjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ProjectService {

  private final ProjectRepository projectRepository;
  private final TaskMapper mapper;

  public ProjectService(ProjectRepository projectRepository, TaskMapper mapper) {
    this.projectRepository = projectRepository;
    this.mapper = mapper;
  }

  public List<ProjectResponse> findAll(String owner) {
    List<Project> projects =
        owner == null || owner.isBlank()
            ? projectRepository.findAll()
            : projectRepository.findByOwnerIgnoreCase(owner);
    return projects.stream().map(mapper::toResponse).toList();
  }

  public ProjectResponse findById(Long id) {
    return projectRepository
        .findById(id)
        .map(mapper::toResponse)
        .orElseThrow(
            () -> new NotFoundException("Проект", id, "f779a174-42c7-44a7-9c1e-8e5590e2cf4b"));
  }

  @Transactional
  public ProjectResponse create(ProjectRequest request) {
    projectRepository
        .findByNameIgnoreCase(request.name())
        .ifPresent(
            existing -> {
              throw new ConflictException(
                  "Проект с названием «" + request.name() + "» уже есть",
                  "bdc78728-0085-4969-ba7b-47a7c5196046");
            });
    Project project = new Project();
    project.setName(request.name());
    project.setOwner(request.owner());
    project.setCreatedAt(request.createdAt() == null ? LocalDate.now() : request.createdAt());
    return mapper.toResponse(projectRepository.save(project));
  }

  @Transactional
  public void delete(Long id) {
    if (!projectRepository.existsById(id)) {
      throw new NotFoundException("Проект", id, "9f39690c-b9c4-45d7-bc17-b373067bdd6b");
    }
    projectRepository.deleteById(id);
  }
}
