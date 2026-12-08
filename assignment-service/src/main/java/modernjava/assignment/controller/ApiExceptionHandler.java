package modernjava.assignment.controller;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import modernjava.assignment.client.TaskServiceUnavailableException;
import modernjava.assignment.exception.ApiException;
import modernjava.assignment.exception.ConflictException;
import modernjava.assignment.exception.InvalidOperationException;
import modernjava.assignment.exception.MissingTaskException;
import modernjava.assignment.exception.NotFoundException;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Единственная точка перевода исключений в HTTP-ответы. Тело всегда ProblemDetail, RFC 7807.
 *
 * <p>Наследование от ResponseEntityExceptionHandler обязательно: базовый класс уже разбирает два
 * десятка собственных исключений Spring MVC (неизвестный путь, чужой метод, неподходящий
 * Content-Type) и знает их коды. Без него перехват Exception отдавал бы 500 вместо 404 и 405.
 */
@RestControllerAdvice
@NullMarked
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(NotFoundException.class)
  public ProblemDetail handleNotFound(NotFoundException exception) {
    return problem(HttpStatus.NOT_FOUND, "Ресурс не найден", "not-found", exception);
  }

  @ExceptionHandler(InvalidOperationException.class)
  public ProblemDetail handleInvalidOperation(InvalidOperationException exception) {
    return problem(HttpStatus.BAD_REQUEST, "Некорректная операция", "invalid-operation", exception);
  }

  @ExceptionHandler(MissingTaskException.class)
  public ProblemDetail handleMissingTask(MissingTaskException exception) {
    return problem(
        HttpStatus.UNPROCESSABLE_CONTENT, "Задача не найдена", "missing-task", exception);
  }

  @ExceptionHandler(ConflictException.class)
  public ProblemDetail handleConflict(ConflictException exception) {
    return problem(HttpStatus.CONFLICT, "Конфликт", "conflict", exception);
  }

  @ExceptionHandler(TaskServiceUnavailableException.class)
  public ProblemDetail handleTaskUnavailable(TaskServiceUnavailableException exception) {
    log.warn("Справочник задач недоступен", exception);
    return problem(
        HttpStatus.SERVICE_UNAVAILABLE,
        "Справочник недоступен",
        "task-service-unavailable",
        "Справочник задач временно недоступен",
        "c4c6d984-b004-4452-a422-2849179b4052");
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ProblemDetail handleDataIntegrity(DataIntegrityViolationException exception) {
    String uuid = "9998faed-92e3-4cdc-bfdf-17c84316b243";
    log.warn("Нарушение ограничения БД [{}]", uuid, exception);
    return problem(
        HttpStatus.CONFLICT,
        "Конфликт",
        "conflict",
        "Операция нарушает ограничения хранилища",
        uuid);
  }

  // Последний рубеж: наружу уходит только нейтральный текст, трассировка остаётся в логе
  @ExceptionHandler(Exception.class)
  public ProblemDetail handleUnexpected(Exception exception) {
    String uuid = "10a17cec-78bc-47f4-8154-dfc899d01e1b";
    log.error("Необработанное исключение [{}]", uuid, exception);
    return problem(
        HttpStatus.INTERNAL_SERVER_ERROR,
        "Внутренняя ошибка сервера",
        "internal",
        "Запрос не обработан, обратитесь к администратору",
        uuid);
  }

  @Override
  protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException exception,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    Map<String, String> errors = new LinkedHashMap<>();
    for (FieldError error : exception.getBindingResult().getFieldErrors()) {
      // getDefaultMessage объявлен @Nullable: у ограничения может не быть текста
      errors.putIfAbsent(
          error.getField(),
          Objects.requireNonNullElse(error.getDefaultMessage(), "Некорректное значение"));
    }
    ProblemDetail problem =
        problem(
            HttpStatus.BAD_REQUEST,
            "Ошибка валидации",
            "validation",
            "Запрос не прошёл проверку",
            "29b477e9-f4a7-455a-b7bb-2cb0f1558608");
    problem.setProperty("errors", errors);
    return ResponseEntity.badRequest().body(problem);
  }

  @Override
  protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException exception,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    String uuid = "25cc9824-0b46-4929-b0d6-36a0331d9204";
    log.warn("Нечитаемое тело запроса [{}]: {}", uuid, exception.getMessage());
    ProblemDetail problem =
        problem(
            HttpStatus.BAD_REQUEST,
            "Некорректное тело запроса",
            "malformed-body",
            "Тело запроса не разобрано: проверьте JSON и допустимые значения перечислений",
            uuid);
    return ResponseEntity.badRequest().body(problem);
  }

  @Override
  protected @Nullable ResponseEntity<Object> handleNoResourceFoundException(
      NoResourceFoundException exception,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    ProblemDetail problem =
        problem(
            HttpStatus.NOT_FOUND,
            "Ресурс не найден",
            "not-found",
            "Обработчик для этого пути не зарегистрирован",
            "965e12bd-37a6-41fa-8411-7c6d894ecefe");
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
  }

  /** Ответы базового класса приходят сюда: проставляем uuid, чтобы поле было в каждой ошибке. */
  @Override
  protected @Nullable ResponseEntity<Object> handleExceptionInternal(
      Exception exception,
      @Nullable Object body,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    ResponseEntity<Object> response =
        super.handleExceptionInternal(exception, body, headers, status, request);
    if (response != null && response.getBody() instanceof ProblemDetail problem) {
      Map<String, Object> properties = problem.getProperties();
      if (properties == null || !properties.containsKey("uuid")) {
        problem.setProperty("uuid", "6d2f0e83-58b1-4c0a-9a2e-0b6f2c4d7e15");
      }
    }
    return response;
  }

  private ProblemDetail problem(
      HttpStatus status, String title, String type, ApiException exception) {
    return problem(status, title, type, exception.getMessage(), exception.getUuid());
  }

  private ProblemDetail problem(
      HttpStatus status, String title, String type, String detail, String uuid) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(title);
    problem.setType(URI.create("urn:problem:" + type));
    problem.setProperty("uuid", uuid);
    return problem;
  }
}
