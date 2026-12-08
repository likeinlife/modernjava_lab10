package modernjava.assignment.config;

import modernjava.assignment.event.AssignmentCreatedEvent;
import modernjava.assignment.service.AssignmentHistoryWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AssignmentCreatedListener {

  private static final Logger log = LoggerFactory.getLogger(AssignmentCreatedListener.class);

  private final LabProperties properties;
  private final AssignmentHistoryWriter historyWriter;

  public AssignmentCreatedListener(
      LabProperties properties, AssignmentHistoryWriter historyWriter) {
    this.properties = properties;
    this.historyWriter = historyWriter;
  }

  @Async("notificationExecutor")
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void onCreated(AssignmentCreatedEvent event) {
    log.info(
        "Канал {}: назначение id={} создано; поток обработки={}, поток запроса={}",
        properties.notificationChannel(),
        event.assignmentId(),
        Thread.currentThread().getName(),
        event.publishingThread());
    historyWriter.recordCreated(event);
  }
}
