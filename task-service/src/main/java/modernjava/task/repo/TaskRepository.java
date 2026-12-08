package modernjava.task.repo;

import java.util.List;
import modernjava.task.entity.Task;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskRepository extends JpaRepository<Task, Long> {

  // EntityGraph снимает N+1 при отдаче списка вместе с проектом
  @Override
  @EntityGraph(attributePaths = "project")
  List<Task> findAll();

  @EntityGraph(attributePaths = "project")
  List<Task> findByProjectId(Long projectId);

  @EntityGraph(attributePaths = "project")
  List<Task> findByTitleContainingIgnoreCase(String fragment);
}
