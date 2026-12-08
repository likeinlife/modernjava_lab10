package modernjava.assignment.exception;

import java.io.Serial;

/**
 * Состояние ресурса не позволяет выполнить операцию: дубликат, занятое имя. Транслируется в 409.
 */
public class ConflictException extends ApiException {

  @Serial private static final long serialVersionUID = 1L;

  public ConflictException(String message, String uuid) {
    super(message, uuid);
  }
}
