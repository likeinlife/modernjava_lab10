package modernjava.assignment.exception;

import java.io.Serial;

/**
 * Базовый класс доменных исключений. Несёт uuid — вручную проставленный идентификатор той самой
 * строки кода, где ошибка выброшена. Он уезжает клиенту в теле ProblemDetail, поэтому по значению
 * из жалобы пользователя место в коде ищется обычным поиском по репозиторию.
 */
public abstract class ApiException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  private final String uuid;

  protected ApiException(String message, String uuid) {
    super(message);
    this.uuid = uuid;
  }

  public String getUuid() {
    return uuid;
  }
}
