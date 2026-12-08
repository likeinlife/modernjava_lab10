package modernjava.task;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Lab6ApplicationTests {

  @Autowired private MockMvc mockMvc;

  @Test
  void publishesOpenApiSpecification() throws Exception {
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.info.title").value("Менеджер задач"))
        .andExpect(jsonPath("$.paths['/api/v1/tasks'].get.tags[0]").value("Задачи"))
        .andExpect(jsonPath("$.paths['/api/v1/projects'].post.responses['409']").exists());
  }

  @Test
  void documentsErrorsAsProblemDetail() throws Exception {
    String problemRef = "$.paths['/api/v1/tasks/{id}'].get.responses";
    mockMvc
        .perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath(problemRef + "['200'].content['application/json'].schema['$ref']")
                .value("#/components/schemas/TaskResponse"))
        .andExpect(
            jsonPath(problemRef + "['404'].content['application/problem+json'].schema['$ref']")
                .value("#/components/schemas/ProblemDetail"))
        .andExpect(
            jsonPath(problemRef + "['500'].content['application/problem+json'].schema['$ref']")
                .value("#/components/schemas/ProblemDetail"))
        .andExpect(jsonPath("$.components.schemas.ProblemDetail.properties.status").exists());
  }
}
