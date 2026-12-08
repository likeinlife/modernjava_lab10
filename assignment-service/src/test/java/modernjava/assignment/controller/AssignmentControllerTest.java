package modernjava.assignment.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import modernjava.assignment.dto.AssignmentResponse;
import modernjava.assignment.entity.AssignmentStatus;
import modernjava.assignment.exception.MissingTaskException;
import modernjava.assignment.service.AssignmentService;
import modernjava.assignment.service.AssignmentService.CreationResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AssignmentController.class)
class AssignmentControllerTest {

  @Autowired private MockMvc mockMvc;

  @MockitoBean private AssignmentService assignmentService;

  @Test
  void createsAssignmentWithLocationAndResponse() throws Exception {
    AssignmentResponse assignment =
        new AssignmentResponse(
            17L,
            4L,
            "Задача",
            "MEDIUM",
            "Руководитель",
            "Исполнитель",
            LocalDate.of(2026, 10, 1),
            new BigDecimal("3.50"),
            Instant.parse("2026-10-01T12:00:00Z"),
            AssignmentStatus.ASSIGNED);
    given(assignmentService.create(eq("test-key"), any()))
        .willReturn(new CreationResult(assignment, false));

    mockMvc
        .perform(
            post("/api/v1/assignments")
                .header("Idempotency-Key", "test-key")
                .contentType("application/json")
                .content(
                    """
                    {"taskId":4,"initiator":"Руководитель","assignee":"Исполнитель","assignmentDate":"2026-10-01","plannedEffort":3.50}
                    """))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location", "/api/v1/assignments/17"))
        .andExpect(jsonPath("$.taskId").value(4))
        .andExpect(jsonPath("$.status").value("ASSIGNED"));
  }

  @Test
  void rejectsInvalidAssignmentRequest() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/assignments")
                .header("Idempotency-Key", "test-key")
                .contentType("application/json")
                .content("{\"taskId\":0,\"initiator\":\"\",\"assignee\":\"\",\"plannedEffort\":0}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.errors.taskId").exists())
        .andExpect(jsonPath("$.errors.assignmentDate").exists());
  }

  @Test
  void returnsUnprocessableContentForMissingTask() throws Exception {
    given(assignmentService.create(eq("test-key"), any())).willThrow(new MissingTaskException(4L));
    mockMvc
        .perform(
            post("/api/v1/assignments")
                .header("Idempotency-Key", "test-key")
                .contentType("application/json")
                .content(
                    """
                {"taskId":4,"initiator":"A","assignee":"B","assignmentDate":"2026-10-01","plannedEffort":3}
                """))
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.detail").value("Задача с id=4 не найдена"));
  }

  @Test
  void requiresIdempotencyKey() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/assignments")
                .contentType("application/json")
                .content(
                    """
                {"taskId":4,"initiator":"A","assignee":"B","assignmentDate":"2026-10-01","plannedEffort":3}
                """))
        .andExpect(status().isBadRequest());
  }
}
