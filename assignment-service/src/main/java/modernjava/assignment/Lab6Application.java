package modernjava.assignment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@ConfigurationPropertiesScan
@SpringBootApplication
public class Lab6Application {

  public static void main(String[] args) {
    SpringApplication.run(Lab6Application.class, args);
  }
}
