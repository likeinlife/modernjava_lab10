package modernjava.assignment.config;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.converter.ResolvedSchema;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.ProblemDetail;

@Configuration
public class OpenApiConfig {

  private static final String PROBLEM_SCHEMA = "ProblemDetail";
  private static final String PROBLEM_MEDIA_TYPE = "application/problem+json";

  @Bean
  public OpenAPI taskManagerOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("Менеджер задач")
                .version("v1")
                .description(
                    "REST API лабораторной работы № 7. Ошибки отдаются в формате RFC 7807"));
  }

  /**
   * Без этого springdoc подставляет в ответы 4xx и 5xx схему возвращаемого типа метода: на 404
   * Swagger UI показывал бы TaskResponse вместо ProblemDetail. Заодно к каждой операции добавляется
   * 500, который обрабатывается глобально и потому не размечен аннотациями.
   */
  @Bean
  public OpenApiCustomizer problemDetailResponses() {
    return openApi -> {
      registerProblemSchema(openApi);
      Content problemContent =
          new Content()
              .addMediaType(
                  PROBLEM_MEDIA_TYPE,
                  new MediaType()
                      .schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM_SCHEMA)));

      openApi
          .getPaths()
          .values()
          .forEach(
              pathItem ->
                  pathItem
                      .readOperations()
                      .forEach(
                          operation -> {
                            operation
                                .getResponses()
                                .forEach(
                                    (code, response) -> {
                                      if (isError(code)) {
                                        response.setContent(problemContent);
                                      }
                                    });
                            operation
                                .getResponses()
                                .addApiResponse(
                                    "500",
                                    new ApiResponse()
                                        .description("Внутренняя ошибка сервера")
                                        .content(problemContent));
                          }));
    };
  }

  private void registerProblemSchema(OpenAPI openApi) {
    ResolvedSchema resolved =
        ModelConverters.getInstance()
            .resolveAsResolvedSchema(new AnnotatedType(ProblemDetail.class).resolveAsRef(false));
    if (openApi.getComponents() == null) {
      openApi.setComponents(new Components());
    }
    openApi.getComponents().addSchemas(PROBLEM_SCHEMA, resolved.schema);
  }

  private boolean isError(String code) {
    try {
      return Integer.parseInt(code) >= 400;
    } catch (NumberFormatException ignored) {
      return false;
    }
  }
}
