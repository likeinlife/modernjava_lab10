package modernjava.assignment.exception;

import java.io.Serial;

/** Запрос синтаксически верен, но бессмысленен для данного ресурса. Транслируется в 400. */
public class InvalidOperationException extends ApiException {

  @Serial private static final long serialVersionUID = 1L;

  public InvalidOperationException(String message, String uuid) {
    super(message, uuid);
  }
}
