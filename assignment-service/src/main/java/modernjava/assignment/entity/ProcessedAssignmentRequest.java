package modernjava.assignment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.Getter;

@Getter
@Entity
@Table(name = "processed_assignment_requests")
public class ProcessedAssignmentRequest {

  @Id
  @Column(name = "idempotency_key", length = 255)
  private String idempotencyKey;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "assignment_id", nullable = false, unique = true)
  private Assignment assignment;
}
