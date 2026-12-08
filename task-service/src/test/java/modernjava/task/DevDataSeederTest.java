package modernjava.task;

import static org.assertj.core.api.Assertions.assertThat;

import modernjava.task.config.DevDataSeeder;
import modernjava.task.repo.ProjectRepository;
import modernjava.task.repo.TaskRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:seed-test;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"test", "seed"})
class DevDataSeederTest {

  @Autowired private DevDataSeeder seeder;
  @Autowired private ProjectRepository projects;
  @Autowired private TaskRepository tasks;

  @Test
  void seedsEmptyDatabaseOnce() throws Exception {
    assertThat(projects.count()).isEqualTo(3);
    assertThat(tasks.count()).isEqualTo(12);

    seeder.run();

    assertThat(projects.count()).isEqualTo(3);
    assertThat(tasks.count()).isEqualTo(12);
  }
}
