package modernjava.task.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "one_time_tasks")
public class OneTimeTask extends Task {

  @Column(name = "completed_at")
  private LocalDate completedAt;

  @Column(name = "spent_hours")
  private Double spentHours;
}
