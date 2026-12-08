package modernjava.task.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "recurring_tasks")
public class RecurringTask extends Task {

  @Enumerated(EnumType.STRING)
  @Column(name = "recurrence_period", length = 16)
  private RecurrencePeriod recurrencePeriod;

  @Column(name = "repeat_count")
  private Integer repeatCount;

  @Column(name = "last_run_at")
  private LocalDate lastRunAt;
}
