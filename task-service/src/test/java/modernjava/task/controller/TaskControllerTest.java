package modernjava.task.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import modernjava.task.dto.TaskResponse;
import modernjava.task.entity.Priority;
import modernjava.task.entity.RecurrencePeriod;
import modernjava.task.exception.InvalidOperationException;
import modernjava.task.exception.NotFoundException;
import modernjava.task.service.TaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TaskController.class)
class TaskControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private TaskService service;

  private static TaskResponse oneTime(Long id, String title) {
    return new TaskResponse(
        id,
        "ONE_TIME",
        title,
        "Описание",
        Priority.HIGH,
        LocalDate.of(2026, 10, 1),
        1L,
        "Редизайн сайта",
        LocalDate.of(2026, 9, 10),
        4.5,
        null,
        null,
        null);
  }

  private static TaskResponse recurring() {
    return new TaskResponse(
        2L,
        "RECURRING",
        "Стендап",
        "Описание",
        Priority.LOW,
        LocalDate.of(2026, 12, 1),
        2L,
        "Инфраструктура",
        null,
        null,
        RecurrencePeriod.DAILY,
        30,
        null);
  }

  @Test
  void listReturnsJsonArray() throws Exception {
    given(service.findAll(null, null))
        .willReturn(List.of(oneTime(1L, "Сверстать главную"), recurring()));

    mockMvc
        .perform(get("/api/v1/tasks"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].id").value(1))
        .andExpect(jsonPath("$[0].kind").value("ONE_TIME"))
        .andExpect(jsonPath("$[0].projectName").value("Редизайн сайта"))
        .andExpect(jsonPath("$[1].kind").value("RECURRING"))
        .andExpect(jsonPath("$[1].recurrencePeriod").value("DAILY"));
  }

  @Test
  void byIdReturnsTask() throws Exception {
    given(service.findById(1L)).willReturn(oneTime(1L, "Сверстать главную"));

    mockMvc
        .perform(get("/api/v1/tasks/1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(1))
        .andExpect(jsonPath("$.title").value("Сверстать главную"))
        .andExpect(jsonPath("$.spentHours").value(4.5));
  }

  @Test
  void byIdReturnsProblemDetailWhenMissing() throws Exception {
    given(service.findById(99L))
        .willThrow(new NotFoundException("Задача", 99L, "37bc5f92-a2f1-411b-a6ca-acdec423caef"));

    mockMvc
        .perform(get("/api/v1/tasks/99"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Ресурс не найден"))
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.type").value("urn:problem:not-found"))
        .andExpect(jsonPath("$.detail").value("Задача с id=99 не найден"))
        .andExpect(jsonPath("$.instance").value("/api/v1/tasks/99"))
        .andExpect(jsonPath("$.uuid").value("37bc5f92-a2f1-411b-a6ca-acdec423caef"));
  }

  @Test
  void createOneTimeReturnsCreatedWithLocation() throws Exception {
    given(service.createOneTime(any())).willReturn(oneTime(10L, "Новая задача"));

    mockMvc
        .perform(
            post("/api/v1/tasks/one-time")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"title":"Новая задача","priority":"HIGH","dueDate":"2026-10-01","projectId":1}
                    """))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", "/api/v1/tasks/10"))
        .andExpect(jsonPath("$.id").value(10));
  }

  @Test
  void rejectsBlankTitle() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/tasks/one-time")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"title":"  ","priority":"HIGH"}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Ошибка валидации"))
        .andExpect(jsonPath("$.errors.title").value("Название обязательно"))
        .andExpect(jsonPath("$.uuid").value("29b477e9-f4a7-455a-b7bb-2cb0f1558608"));
  }

  @Test
  void rejectsNonPositiveRepeatCount() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/tasks/recurring")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"title":"Стендап","priority":"LOW","recurrencePeriod":"DAILY","repeatCount":0}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(
            jsonPath("$.errors.repeatCount").value("Число повторений должно быть больше нуля"));
  }

  @Test
  void rejectsFieldsOfAnotherTaskKind() throws Exception {
    given(service.update(eq(1L), any()))
        .willThrow(
            new InvalidOperationException(
                "У разовой задачи нельзя задать поля повторяющейся задачи",
                "f1ab6d4c-816e-4888-b551-ffe4d11665a8"));

    mockMvc
        .perform(
            put("/api/v1/tasks/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"title":"Задача","priority":"HIGH","recurrencePeriod":"WEEKLY"}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Некорректная операция"))
        .andExpect(jsonPath("$.type").value("urn:problem:invalid-operation"))
        .andExpect(jsonPath("$.uuid").value("f1ab6d4c-816e-4888-b551-ffe4d11665a8"));
  }

  @Test
  void unknownPathReturnsProblemDetail() throws Exception {
    mockMvc
        .perform(get("/api/v1/tasks/"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Ресурс не найден"))
        .andExpect(jsonPath("$.uuid").value("965e12bd-37a6-41fa-8411-7c6d894ecefe"));
  }

  @Test
  void unsupportedMethodReturnsMethodNotAllowed() throws Exception {
    mockMvc
        .perform(patch("/api/v1/tasks/1"))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.uuid").value("6d2f0e83-58b1-4c0a-9a2e-0b6f2c4d7e15"));
  }

  @Test
  void nonNumericIdReturnsBadRequest() throws Exception {
    mockMvc
        .perform(get("/api/v1/tasks/абв"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
  }
}
