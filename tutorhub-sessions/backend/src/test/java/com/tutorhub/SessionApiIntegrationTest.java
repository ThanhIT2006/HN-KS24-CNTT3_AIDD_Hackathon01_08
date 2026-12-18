package com.tutorhub;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.http.MediaType;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SessionApiIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper objectMapper;

  private void assertOrdered(JsonNode sessionsNode) {
    assertTrue(sessionsNode.isArray());
    for (int i = 1; i < sessionsNode.size(); i++) {
      JsonNode prev = sessionsNode.get(i - 1);
      JsonNode curr = sessionsNode.get(i);
      LocalDate prevDate = LocalDate.parse(prev.get("sessionDate").asText());
      LocalDate currDate = LocalDate.parse(curr.get("sessionDate").asText());
      int dateCmp = currDate.compareTo(prevDate); // prevDate >= currDate (DESC)
      assertTrue(dateCmp <= 0, "Expected sessionDate DESC at index " + i);
      if (dateCmp == 0) {
        LocalTime prevTime = LocalTime.parse(prev.get("startTime").asText());
        LocalTime currTime = LocalTime.parse(curr.get("startTime").asText());
        int timeCmp = prevTime.compareTo(currTime); // prevTime <= currTime (ASC)
        assertTrue(timeCmp <= 0, "Expected startTime ASC at index " + i);
        if (timeCmp == 0) {
          long prevId = prev.get("id").asLong();
          long currId = curr.get("id").asLong();
          assertTrue(prevId < currId, "Expected id ASC at index " + i);
        }
      }
    }
  }

  @Test
  void listSessions_ordersByDateDescStartTimeAscIdAsc_includingSameDateTieBreaks() throws Exception {
    MvcResult result = mockMvc.perform(get("/api/sessions"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessions").isArray())
        .andReturn();

    JsonNode sessions = objectMapper.readTree(result.getResponse().getContentAsString()).get("sessions");
    assertOrdered(sessions);

    List<Long> idsOnToday = new ArrayList<>();
    for (JsonNode s : sessions) {
      if ("2026-12-23".equals(s.get("sessionDate").asText())) {
        idsOnToday.add(s.get("id").asLong());
      }
    }
    assertEquals(List.of(1L, 3L, 2L), idsOnToday);
  }

  @Test
  void listSessions_filterByStatus_preservesOrder() throws Exception {
    MvcResult result = mockMvc.perform(get("/api/sessions").param("status", "PENDING"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessions[*].status", everyItem(is("PENDING"))))
        .andReturn();

    JsonNode sessions = objectMapper.readTree(result.getResponse().getContentAsString()).get("sessions");
    assertOrdered(sessions);
  }

  @Test
  void listSessions_filterByValidStudentId_returnsOnlyThatStudentsSessionsOrdered() throws Exception {
    MvcResult result = mockMvc.perform(get("/api/sessions").param("studentId", "3"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessions[*].student.id", everyItem(is(3))))
        .andReturn();

    JsonNode sessions = objectMapper.readTree(result.getResponse().getContentAsString()).get("sessions");
    assertTrue(sessions.size() > 0);
    assertOrdered(sessions);
  }

  @Test
  void listSessions_filterByStudentIdAndStatus_returnsIntersectionOrdered() throws Exception {
    MvcResult result = mockMvc.perform(get("/api/sessions")
            .param("studentId", "2")
            .param("status", "CONFIRMED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessions[*].student.id", everyItem(is(2))))
        .andExpect(jsonPath("$.sessions[*].status", everyItem(is("CONFIRMED"))))
        .andReturn();

    JsonNode sessions = objectMapper.readTree(result.getResponse().getContentAsString()).get("sessions");
    assertTrue(sessions.size() > 0);
    assertOrdered(sessions);
  }

  @Test
  void listSessions_invalidStudentId_returns400() throws Exception {
    for (String badId : List.of("0", "-1", "1.5", "abc")) {
      mockMvc.perform(get("/api/sessions").param("studentId", badId))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error", notNullValue()));
    }
  }

  @Test
  void listSessions_nonExistentStudentId_returns404() throws Exception {
    mockMvc.perform(get("/api/sessions").param("studentId", "9999"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  void confirmSession_pendingToday_succeedsAndDoesNotMutateOtherFields() throws Exception {
    mockMvc.perform(patch("/api/sessions/2/confirm"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.id").value(2))
        .andExpect(jsonPath("$.session.status").value("CONFIRMED"))
        .andExpect(jsonPath("$.session.sessionDate").value("2026-12-23"))
        .andExpect(jsonPath("$.session.startTime").value("18:00"))
        .andExpect(jsonPath("$.session.hours").value(2))
        .andExpect(jsonPath("$.session.price").value(360000))
        .andExpect(jsonPath("$.session.extensionFee").value(0));

    // Second confirmation attempt must fail with 409
    mockMvc.perform(patch("/api/sessions/2/confirm"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  void confirmSession_pendingFuture_succeeds() throws Exception {
    mockMvc.perform(patch("/api/sessions/4/confirm"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.id").value(4))
        .andExpect(jsonPath("$.session.status").value("CONFIRMED"));

    mockMvc.perform(get("/api/sessions").param("status", "CONFIRMED"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sessions[*].id", hasItem(4)));
  }

  @Test
  void confirmSession_pendingPast_returns409() throws Exception {
    mockMvc.perform(patch("/api/sessions/19/confirm"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  void confirmSession_nonPendingStatuses_return409() throws Exception {
    // 1 = CONFIRMED, 11 = COMPLETED, 9 = CANCELLED
    for (long id : List.of(1L, 11L, 9L)) {
      mockMvc.perform(patch("/api/sessions/" + id + "/confirm"))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.error", notNullValue()));
    }
  }

  @Test
  void confirmSession_notFound_returns404() throws Exception {
    mockMvc.perform(patch("/api/sessions/99999/confirm"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  void confirmSession_invalidPathId_returns400() throws Exception {
    mockMvc.perform(patch("/api/sessions/abc/confirm"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  void relatedApis_healthStudentsTutorsAndCreateSession_noRegression() throws Exception {
    mockMvc.perform(get("/api/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ok").value(true))
        .andExpect(jsonPath("$.today").value("2026-12-23"));

    mockMvc.perform(get("/api/students"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.students.length()").value(4));

    mockMvc.perform(get("/api/tutors"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tutors.length()").value(6));

    mockMvc.perform(post("/api/sessions")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"tutorId":2,"studentId":3,"sessionDate":"2026-12-30","startTime":"10:00","hours":2}
                """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.session.status").value("PENDING"))
        .andExpect(jsonPath("$.session.price").value(320000));
  }
}
