package modernjava.assignment.exception;

import java.io.Serial;

/** Ресурс не найден. Транслируется в 404. */
public class NotFoundException extends ApiException {

  @Serial private static final long serialVersionUID = 1L;

  public NotFoundException(String resource, Long id, String uuid) {
    super(resource + " с id=" + id + " не найден", uuid);
  }
}
