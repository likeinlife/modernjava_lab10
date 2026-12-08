package modernjava.assignment.client;

import java.net.http.HttpTimeoutException;
import java.util.function.Predicate;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

public class RetryableTaskFailure implements Predicate<Throwable> {
  @Override
  public boolean test(Throwable failure) {
    return failure instanceof TaskServiceUnavailableException
        && (failure.getCause() instanceof HttpServerErrorException
            || (failure.getCause() instanceof ResourceAccessException access
                && access.contains(HttpTimeoutException.class)));
  }
}
