package modernjava.assignment.exception;

import java.io.Serial;

public class MissingTaskException extends ApiException {

  @Serial private static final long serialVersionUID = 1L;

  public MissingTaskException(Long taskId) {
    super("Задача с id=" + taskId + " не найдена", "ec42be6d-3ab5-456b-a812-29c79322d0de");
  }
}
