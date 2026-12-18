package com.tutorhub;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tutorhub.dto.ExtendSessionRequest;
import com.tutorhub.model.SessionExtension;
import com.tutorhub.model.TutoringSession;
import com.tutorhub.repository.SessionExtensionRepository;
import com.tutorhub.repository.TutoringSessionRepository;
import com.tutorhub.service.SessionService;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class SessionExtensionIntegrationTest {

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper objectMapper;

  @Autowired
  private TutoringSessionRepository sessionRepository;

  @SpyBean
  private SessionExtensionRepository sessionExtensionRepository;

  @Autowired
  private SessionService sessionService;

  @Test
  @Transactional
  void extendSession_invalidExtraHours_returns400() throws Exception {
    List<String> invalidPayloads = List.of(
        "{\"extraHours\": 0}",
        "{\"extraHours\": 3}",
        "{\"extraHours\": -1}",
        "{\"extraHours\": 1.5}",
        "{\"extraHours\": \"abc\"}",
        "{\"extraHours\": \"1\"}",
        "{}"
    );
    for (String payload : invalidPayloads) {
      mockMvc.perform(post("/api/sessions/8/extend")
              .contentType(MediaType.APPLICATION_JSON)
              .content(payload))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error", notNullValue()));
    }

    mockMvc.perform(post("/api/sessions/8/extend"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  @Transactional
  void extendSession_statusDateAndNotFoundChecks() throws Exception {
    // Non-existent -> 404
    mockMvc.perform(post("/api/sessions/99999/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error", notNullValue()));

    // COMPLETED (#11) and CANCELLED (#9) -> 409
    for (long id : List.of(11L, 9L)) {
      mockMvc.perform(post("/api/sessions/" + id + "/extend")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"extraHours\": 1}"))
          .andExpect(status().isConflict())
          .andExpect(jsonPath("$.error", notNullValue()));
    }

    // Past PENDING (#19 on 2026-12-20 < TODAY 2026-12-23) -> 409
    mockMvc.perform(post("/api/sessions/19/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));

    // PENDING on TODAY (#3 on 2026-12-23, 09:00-10:00, student #3 has limit 6) -> OK
    mockMvc.perform(post("/api/sessions/3/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.status").value("PENDING"))
        .andExpect(jsonPath("$.session.hours").value(2));
  }

  @Test
  @Transactional
  void extendSession_feeCalculationCross18_andAccumulation_andHistoryOrder() throws Exception {
    // Session #8: 15:00-17:00, tutor #3 (180000/h), price=360000, student #4 (limit 10h, week total=4h)
    // Extend +2h => 17:00-18:00 (180000) + 18:00-19:00 (270000) = 450000
    mockMvc.perform(post("/api/sessions/8/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 2}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.id").value(8))
        .andExpect(jsonPath("$.session.hours").value(4))
        .andExpect(jsonPath("$.session.startTime").value("15:00"))
        .andExpect(jsonPath("$.session.endTime").value("19:00"))
        .andExpect(jsonPath("$.session.price").value(360000))
        .andExpect(jsonPath("$.session.extensionCount").value(1))
        .andExpect(jsonPath("$.session.extensionFee").value(450000))
        .andExpect(jsonPath("$.fee").value(450000))
        .andExpect(jsonPath("$.history", hasSize(1)))
        .andExpect(jsonPath("$.history[0].oldEndTime").value("17:00"))
        .andExpect(jsonPath("$.history[0].newEndTime").value("19:00"))
        .andExpect(jsonPath("$.history[0].extraHours").value(2))
        .andExpect(jsonPath("$.history[0].fee").value(450000))
        .andExpect(jsonPath("$.history[0].createdAt", notNullValue()));

    // Second extension (+2h => 19:00-21:00, total 6h > 3h allowed!): 2 * 270000 = 540000
    mockMvc.perform(post("/api/sessions/8/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 2}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.hours").value(6))
        .andExpect(jsonPath("$.session.endTime").value("21:00"))
        .andExpect(jsonPath("$.session.price").value(360000))
        .andExpect(jsonPath("$.session.extensionCount").value(2))
        .andExpect(jsonPath("$.session.extensionFee").value(990000))
        .andExpect(jsonPath("$.fee").value(540000))
        .andExpect(jsonPath("$.history", hasSize(2)))
        .andExpect(jsonPath("$.history[1].oldEndTime").value("19:00"))
        .andExpect(jsonPath("$.history[1].newEndTime").value("21:00"))
        .andExpect(jsonPath("$.history[1].extraHours").value(2))
        .andExpect(jsonPath("$.history[1].fee").value(540000));

    // History endpoint returns the same 2 records in ascending order
    mockMvc.perform(get("/api/sessions/8/extensions"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.extensions", hasSize(2)))
        .andExpect(jsonPath("$.extensions[0].oldEndTime").value("17:00"))
        .andExpect(jsonPath("$.extensions[1].oldEndTime").value("19:00"));

    // Third extension on #8 -> 409 max 2 extensions
    mockMvc.perform(post("/api/sessions/8/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  @Transactional
  void extendSession_maxExtensionsLimit_blocksSeededSessionWithTwoExtensions() throws Exception {
    // Session #7 in init.sql already has extensionCount = 2
    mockMvc.perform(post("/api/sessions/7/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  @Transactional
  void extendSession_closingTime21Rules() throws Exception {
    // Session #6: 19:00-20:00 (student #2: 7h/8h limit). +2h => 21:00 -> 22:00 => 409
    mockMvc.perform(post("/api/sessions/6/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 2}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));

    // Session #6 +1h => 20:00 -> 21:00 (exact 21:00, exact 8/8 weekly limit) => 200 OK
    mockMvc.perform(post("/api/sessions/6/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.endTime").value("21:00"));

    // Session #20: 20:00-21:00 => +1h => 22:00 => 409
    mockMvc.perform(post("/api/sessions/20/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  @Transactional
  void extendSession_weeklyHourLimitRules_includeCompletedAndExcludeCancelled() throws Exception {
    // Student #1 has weeklyHourLimit=6. In 2026-12-21..27: #1(2h) + #21(2h) + #5(2h) = 6h (#9 CANCELLED ignored).
    // Extending #5 by 1h => 7 > 6 => 409
    mockMvc.perform(post("/api/sessions/5/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));

    // Student #2 has weeklyHourLimit=8. In 2026-12-21..27: #22(2h COMPLETED) + #10(2h) + #2(2h) + #6(1h) = 7h.
    // Extending #2 (18:00-20:00) by 1h => 8 <= 8 and ends at 21:00 => OK
    mockMvc.perform(post("/api/sessions/2/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.session.hours").value(3));

    // Subsequent extension on #6 (same week, now 8h booked) => 9 > 8 => 409
    mockMvc.perform(post("/api/sessions/6/extend")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"extraHours\": 1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  @Transactional
  void listSessionExtensions_emptyAndNotFound() throws Exception {
    mockMvc.perform(get("/api/sessions/4/extensions"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.extensions", hasSize(0)));

    mockMvc.perform(get("/api/sessions/99999/extensions"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error", notNullValue()));
  }

  @Test
  void extendSession_rollsBackSessionChangesIfHistoryInsertFails() throws Exception {
    TutoringSession before = sessionRepository.findById(8L).orElseThrow();
    int originalHours = before.getHours();
    int originalCount = before.getExtensionCount();
    int originalFee = before.getExtensionFee();

    doThrow(new RuntimeException("Simulated DB history failure"))
        .when(sessionExtensionRepository)
        .save(any(SessionExtension.class));

    ExtendSessionRequest request = new ExtendSessionRequest();
    request.setExtraHours(objectMapper.readTree("1"));

    assertThrows(RuntimeException.class, () -> sessionService.extendSession(8L, request));

    TutoringSession after = sessionRepository.findById(8L).orElseThrow();
    assertEquals(originalHours, after.getHours());
    assertEquals(originalCount, after.getExtensionCount());
    assertEquals(originalFee, after.getExtensionFee());
    assertTrue(sessionExtensionRepository.findBySessionIdOrderByCreatedAtAscIdAsc(8L).isEmpty());
  }
}
