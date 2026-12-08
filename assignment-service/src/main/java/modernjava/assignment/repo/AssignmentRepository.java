package modernjava.assignment.repo;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import modernjava.assignment.entity.Assignment;
import modernjava.assignment.entity.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

  List<Assignment> findAllByStatus(AssignmentStatus status);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select assignment from Assignment assignment where assignment.id = :id")
  Optional<Assignment> findByIdForUpdate(Long id);

  long countByStatus(AssignmentStatus status);
}
