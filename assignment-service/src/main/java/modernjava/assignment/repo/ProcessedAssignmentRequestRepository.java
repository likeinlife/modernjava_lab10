package modernjava.assignment.repo;

import java.util.Optional;
import modernjava.assignment.entity.Assignment;
import modernjava.assignment.entity.ProcessedAssignmentRequest;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface ProcessedAssignmentRequestRepository
    extends Repository<ProcessedAssignmentRequest, String> {

  @Query("select r.assignment from ProcessedAssignmentRequest r where r.idempotencyKey = :key")
  Optional<Assignment> findAssignment(String key);

  @Modifying
  @Query(
      value =
          """
      insert into processed_assignment_requests (idempotency_key, assignment_id)
      values (:key, :assignmentId)
      """,
      nativeQuery = true)
  void record(String key, Long assignmentId);
}
