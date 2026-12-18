package com.tutorhub;

import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutorhub.dto.CompleteSessionRequest;
import com.tutorhub.model.SessionStatus;
import com.tutorhub.model.Student;
import com.tutorhub.model.Tutor;
import com.tutorhub.model.TutoringSession;
import com.tutorhub.repository.StudentRepository;
import com.tutorhub.repository.TutorRepository;
import com.tutorhub.repository.TutoringSessionRepository;
import com.tutorhub.service.SessionService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
class SessionCompletionAndReportIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper objectMapper;

  @SpyBean
  private TutoringSessionRepository sessionRepository;

  @Autowired
  private StudentRepository studentRepository;

  @Autowired
  private TutorRepository tutorRepository;

  @Autowired
  private SessionService sessionService;

  @Test
  @Transactional
  void completeSession_statusDateAndNotFoundRules() throws Exception {
    // Not found -> 404
    mockMvc.perform(post("/api/sessions/99999/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 0}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error", notNullValue()));

    // PENDING (#2), COMPLETED (#11), CANCELLED (#9) -> 409
    for (long id : List.of(2L, 11L, 9L)) {
      mockMvc.perform(post("/api/sessions/" + id + "/complete")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"pointsUsed\": 0}"))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.error", notNullValue()));
    }

    // CONFIRMED in future (#5 on 2026-12-26 > TODAY 2026-12-23) -> 409
    mockMvc.perform(post("/api/sessions/5/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 0}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));

    // CONFIRMED on TODAY (#1 on 2026-12-23) -> 200 OK
    mockMvc.perform(post("/api/sessions/1/complete"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.status").value("COMPLETED"))
        .andExpect(jsonPath("$.session.pointsUsed").value(0))
        .andExpect(jsonPath("$.session.paidAmount").value(400000))
        .andExpect(jsonPath("$.session.pointsEarned").value(40))
        .andExpect(jsonPath("$.session.completedDate").value("2026-12-23"))
        .andExpect(jsonPath("$.session.actualHours").value(2))
        .andExpect(jsonPath("$.student.points").value(160));
  }

  @Test
  @Transactional
  void completeSession_exampleFromSpec_andLocksAfterCompletion() throws Exception {
    // Session #10: price=500000, status=CONFIRMED, date=2026-12-22 (< TODAY), student #2 has 40 points
    mockMvc.perform(post("/api/sessions/10/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 40}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.id").value(10))
        .andExpect(jsonPath("$.session.status").value("COMPLETED"))
        .andExpect(jsonPath("$.session.pointsUsed").value(40))
        .andExpect(jsonPath("$.session.paidAmount").value(460000))
        .andExpect(jsonPath("$.session.pointsEarned").value(46))
        .andExpect(jsonPath("$.session.completedDate").value("2026-12-23"))
        .andExpect(jsonPath("$.student.id").value(2))
        .andExpect(jsonPath("$.student.points").value(46));

    // Subsequent complete, extend, or confirm must all return 409
    mockMvc.perform(post("/api/sessions/10/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 0}"))
        .andExpect(status().isConflict());

    mockMvc.perform(post("/api/sessions/10/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isConflict());

    mockMvc.perform(patch("/api/sessions/10/confirm"))
        .andExpect(status().isConflict());
  }

  @Test
  @Transactional
  void completeSession_pointsValidationAndBoundaries() throws Exception {
    // Invalid pointsUsed -> 400
    for (String body : List.of(
        "{\"pointsUsed\": -1}",
        "{\"pointsUsed\": 1.5}",
        "{\"pointsUsed\": \"abc\"}",
        "{\"pointsUsed\": \"10\"}")) {
      mockMvc.perform(post("/api/sessions/1/complete")
              .contentType(MediaType.APPLICATION_JSON)
              .content(body))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error", notNullValue()));
    }

    // Session #10: totalAmount = 500000 (max 30% = 150), student #2 has 40 points -> 41 > 40 => 409
    mockMvc.perform(post("/api/sessions/10/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 41}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));

    // Session #1: totalAmount = 400000 (max 30% = 120), student #1 has 120 points
    // 121 exceeds 30% -> 409
    Student s1 = studentRepository.findById(1L).orElseThrow();
    s1.setPoints(500);
    studentRepository.save(s1);

    mockMvc.perform(post("/api/sessions/1/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 121}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));

    // Exact 30% limit (120) -> 200 OK; paidAmount = 280000 -> pointsEarned = 28; student = 500 - 120 + 28 = 408
    mockMvc.perform(post("/api/sessions/1/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 120}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.paidAmount").value(280000))
        .andExpect(jsonPath("$.session.pointsEarned").value(28))
        .andExpect(jsonPath("$.student.points").value(408));
  }

  @Test
  @Transactional
  void completeSession_nonMultipleOf10kFloorAndExtensionFeeIncluded() throws Exception {
    // Build a CONFIRMED session on TODAY with price=200000, extensionFee=218000 -> total=418000
    // maxPointsAllowed = floor(418000 * 30 / 100 / 1000) = floor(125.4) = 125
    Tutor tutor = tutorRepository.findById(1L).orElseThrow();
    Student student = studentRepository.findById(4L).orElseThrow(); // 300 points

    TutoringSession session = new TutoringSession();
    session.setTutor(tutor);
    session.setStudent(student);
    session.setSessionDate(LocalDate.of(2026, 12, 23));
    session.setStartTime(LocalTime.of(13, 0));
    session.setHours(2);
    session.setPrice(200000);
    session.setExtensionFee(218000);
    session.setStatus(SessionStatus.CONFIRMED);
    session = sessionRepository.save(session);

    // 126 exceeds floor(125.4) -> 409
    mockMvc.perform(post("/api/sessions/" + session.getId() + "/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 126}"))
        .andExpect(status().isConflict());

    // 125 -> paidAmount = 418000 - 125000 = 293000 -> pointsEarned = floor(293000 / 10000) = 29
    mockMvc.perform(post("/api/sessions/" + session.getId() + "/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 125}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.paidAmount").value(293000))
        .andExpect(jsonPath("$.session.pointsEarned").value(29))
        .andExpect(jsonPath("$.student.points").value(300 - 125 + 29));
  }

  @Test
  @Transactional
  void completeSession_shortenedActualHoursRules() throws Exception {
    // Invalid actualHours -> 400
    for (String body : List.of(
        "{\"pointsUsed\": 0, \"actualHours\": 0}",
        "{\"pointsUsed\": 0, \"actualHours\": -1}",
        "{\"pointsUsed\": 0, \"actualHours\": 1.5}",
        "{\"pointsUsed\": 0, \"actualHours\": \"abc\"}",
        "{\"pointsUsed\": 0, \"actualHours\": 3}")) {
      mockMvc.perform(post("/api/sessions/1/complete")
              .contentType(MediaType.APPLICATION_JSON)
              .content(body))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error", notNullValue()));
    }

    // Valid shortened actualHours = 1 on 2h session #1 (price=400000)
    mockMvc.perform(post("/api/sessions/1/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 0, \"actualHours\": 1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.status").value("COMPLETED"))
        .andExpect(jsonPath("$.session.actualHours").value(1))
        .andExpect(jsonPath("$.session.hours").value(2))
        .andExpect(jsonPath("$.session.price").value(400000))
        .andExpect(jsonPath("$.session.paidAmount").value(400000))
        .andExpect(jsonPath("$.session.pointsEarned").value(40));
  }

  @Test
  void completeSession_rollsBackStudentPointsIfSessionSaveFails() throws Exception {
    Student beforeStudent = studentRepository.findById(2L).orElseThrow();
    int originalPoints = beforeStudent.getPoints();

    doThrow(new RuntimeException("Simulated session save failure"))
        .when(sessionRepository)
        .save(any(TutoringSession.class));

    CompleteSessionRequest request = new CompleteSessionRequest();
    request.setPointsUsed(objectMapper.readTree("40"));

    assertThrows(RuntimeException.class, () -> sessionService.completeSession(10L, request));

    Student afterStudent = studentRepository.findById(2L).orElseThrow();
    TutoringSession afterSession = sessionRepository.findById(10L).orElseThrow();
    assertEquals(originalPoints, afterStudent.getPoints());
    assertEquals(SessionStatus.CONFIRMED, afterSession.getStatus());
  }

  @Test
  @Transactional
  void reportSessions_validationAndEdgeCases() throws Exception {
    // Missing params, invalid formats, non-existent date, from > to -> 400
    mockMvc.perform(get("/api/reports/sessions")).andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-12-01")).andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/sessions").param("to", "2026-12-31")).andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-12-1").param("to", "2026-12-31"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-02-30").param("to", "2026-03-01"))
        .andExpect(status().isBadRequest());
    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-12-31").param("to", "2026-12-01"))
        .andExpect(status().isBadRequest());

    // Empty range -> all 0
    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-01-01").param("to", "2026-01-31"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedCount").value(0))
        .andExpect(jsonPath("$.cancelledCount").value(0))
        .andExpect(jsonPath("$.cancelRate").value(0))
        .andExpect(jsonPath("$.revenue").value(0));

    // Only COMPLETED on exact boundary date 2026-12-12 (#17, paidAmount=440000) -> cancelRate = 0
    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-12-12").param("to", "2026-12-12"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedCount").value(1))
        .andExpect(jsonPath("$.cancelledCount").value(0))
        .andExpect(jsonPath("$.cancelRate").value(0))
        .andExpect(jsonPath("$.revenue").value(440000));

    // Only CANCELLED on exact boundary date 2026-12-15 (#16) -> cancelRate = 100, revenue = 0
    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-12-15").param("to", "2026-12-15"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedCount").value(0))
        .andExpect(jsonPath("$.cancelledCount").value(1))
        .andExpect(jsonPath("$.cancelRate").value(100))
        .andExpect(jsonPath("$.revenue").value(0));

    // Range 2026-12-22..2026-12-25: has #9 CANCELLED, #10 CONFIRMED, #1/#2/#3/#4/#6/#21 -> excludes PENDING/CONFIRMED
    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-12-22").param("to", "2026-12-25"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedCount").value(0))
        .andExpect(jsonPath("$.cancelledCount").value(1))
        .andExpect(jsonPath("$.cancelRate").value(100))
        .andExpect(jsonPath("$.revenue").value(0));

    // Range 2026-12-12..2026-12-21 in init.sql:
    // COMPLETED: #11(300k), #12(610k paid after 50pts), #13(500k incl extFee), #15(320k), #17(440k), #22(300k) = 6
    // CANCELLED: #14, #16 = 2. Total revenue = 2470000.
    // Complete #10 (2026-12-22, 460k after 40pts) and mark a test cancelled? Instead query 2026-12-16..2026-12-22 after completing #10
    // Wait: let's test exact 7 completed / 1 cancelled = 12.5% -> 13% using range 2026-12-12..2026-12-22 after removing #14 or adding 1 completed in 2026-12-01..2026-12-10:
    // Add 1 COMPLETED on 2026-12-18 (or complete #10 on 2026-12-22) and query 2026-12-16..2026-12-25? Let's test 7/1 directly:
    // Complete #10 (date 2026-12-22, paidAmount 460000) and change #14 from CANCELLED? Even simpler:
    // In 2026-12-18..2026-12-25: #13(COMPLETED 500k), #12(COMPLETED 610k), #11(COMPLETED 300k), #22(COMPLETED 300k), #9(CANCELLED) -> 4 completed, 1 cancelled.
    // Complete #10 (460k) + create 2 COMPLETED sessions in 2026-12-18..2026-12-25 => 7 completed, 1 cancelled -> 12.5% => 13%!
    mockMvc.perform(post("/api/sessions/10/complete")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"pointsUsed\": 40}"))
        .andExpect(status().isOk());

    Tutor tutor = tutorRepository.findById(1L).orElseThrow();
    Student student = studentRepository.findById(3L).orElseThrow();
    for (int i = 0; i < 2; i++) {
      TutoringSession extra = new TutoringSession();
      extra.setTutor(tutor);
      extra.setStudent(student);
      extra.setSessionDate(LocalDate.of(2026, 12, 20));
      extra.setStartTime(LocalTime.of(10 + i, 0));
      extra.setHours(1);
      extra.setPrice(200000);
      extra.setPaidAmount(200000);
      extra.setStatus(SessionStatus.COMPLETED);
      sessionRepository.save(extra);
    }

    mockMvc.perform(get("/api/reports/sessions").param("from", "2026-12-18").param("to", "2026-12-25"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.completedCount").value(7))
        .andExpect(jsonPath("$.cancelledCount").value(1))
        .andExpect(jsonPath("$.cancelRate").value(13))
        .andExpect(jsonPath("$.revenue").value(500000 + 610000 + 300000 + 300000 + 460000 + 200000 + 200000));
  }
}
