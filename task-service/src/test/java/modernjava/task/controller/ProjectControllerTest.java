package modernjava.task.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import modernjava.task.dto.ProjectResponse;
import modernjava.task.exception.ConflictException;
import modernjava.task.service.ProjectService;
import modernjava.task.service.TaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ProjectController.class)
class ProjectControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private ProjectService projectService;

  @MockitoBean private TaskService taskService;

  private static ProjectResponse project(Long id, String name) {
    return new ProjectResponse(id, name, "Ванечкин К.", LocalDate.of(2026, 1, 15));
  }

  @Test
  void listReturnsJsonArray() throws Exception {
    given(projectService.findAll(null))
        .willReturn(List.of(project(1L, "Редизайн сайта"), project(2L, "Инфраструктура")));

    mockMvc
        .perform(get("/api/v1/projects"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].name").value("Редизайн сайта"))
        .andExpect(jsonPath("$[0].owner").value("Ванечкин К."))
        .andExpect(jsonPath("$[0].createdAt").value("2026-01-15"));
  }

  @Test
  void createReturnsCreatedWithLocation() throws Exception {
    given(projectService.create(any())).willReturn(project(7L, "Новый проект"));

    mockMvc
        .perform(
            post("/api/v1/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"name":"Новый проект","owner":"Ванечкин К."}
                    """))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", "/api/v1/projects/7"))
        .andExpect(jsonPath("$.id").value(7));
  }

  @Test
  void createReturnsConflictOnDuplicateName() throws Exception {
    given(projectService.create(any()))
        .willThrow(
            new ConflictException(
                "Проект с названием «Редизайн сайта» уже есть",
                "bdc78728-0085-4969-ba7b-47a7c5196046"));

    mockMvc
        .perform(
            post("/api/v1/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"name":"Редизайн сайта","owner":"Ванечкин К."}
                    """))
        .andExpect(status().isConflict())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Конфликт"))
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.type").value("urn:problem:conflict"))
        .andExpect(jsonPath("$.uuid").value("bdc78728-0085-4969-ba7b-47a7c5196046"));
  }

  @Test
  void rejectsBlankOwner() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"name":"Проект","owner":""}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.owner").value("Владелец обязателен"));
  }
}
