package modernjava.assignment.client;

public class TaskServiceUnavailableException extends RuntimeException {
  public TaskServiceUnavailableException(Throwable cause) {
    super("Справочник задач недоступен", cause);
  }
}
