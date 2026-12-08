package modernjava.assignment.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.util.StringUtils;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskView(Long id, String title, String priority) {
  boolean fitsSnapshot() {
    return StringUtils.hasText(title)
        && title.length() <= 160
        && StringUtils.hasText(priority)
        && priority.length() <= 16;
  }
}
