package modernjava.task.repo;

import java.util.List;
import java.util.Optional;
import modernjava.task.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<Project, Long> {

  Optional<Project> findByNameIgnoreCase(String name);

  List<Project> findByOwnerIgnoreCase(String owner);
}
