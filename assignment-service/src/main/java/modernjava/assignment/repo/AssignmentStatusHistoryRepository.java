package modernjava.assignment.repo;

import java.util.List;
import modernjava.assignment.entity.AssignmentStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssignmentStatusHistoryRepository
    extends JpaRepository<AssignmentStatusHistory, Long> {

  List<AssignmentStatusHistory> findAllByAssignmentId(Long assignmentId);
}
