package com.tutorhub.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.tutorhub.dto.CompleteSessionRequest;
import com.tutorhub.dto.CompleteSessionResponse;
import com.tutorhub.dto.CreateSessionRequest;
import com.tutorhub.dto.ExtendSessionRequest;
import com.tutorhub.dto.ExtendSessionResponse;
import com.tutorhub.dto.SessionReportResponse;
import com.tutorhub.exception.ApiException;
import com.tutorhub.model.SessionExtension;
import com.tutorhub.model.SessionStatus;
import com.tutorhub.model.Student;
import com.tutorhub.model.Tutor;
import com.tutorhub.model.TutoringSession;
import com.tutorhub.repository.SessionExtensionRepository;
import com.tutorhub.repository.StudentRepository;
import com.tutorhub.repository.TutorRepository;
import com.tutorhub.repository.TutoringSessionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SessionService {
  public static final LocalTime OPENING_TIME = LocalTime.of(8, 0);
  public static final LocalTime CLOSING_TIME = LocalTime.of(21, 0);
  public static final LocalTime EVENING_SURCHARGE_START = LocalTime.of(18, 0);
  public static final int EVENING_SURCHARGE_PERCENT = 150;
  public static final int MAX_BOOKED_HOURS = 3;
  public static final int MAX_EXTENSIONS = 2;
  public static final int POINT_VALUE_VND = 1000;
  public static final int POINTS_EARNED_STEP_VND = 10000;
  public static final int MAX_POINTS_USAGE_PERCENT = 30;

  private final TutoringSessionRepository sessionRepository;
  private final TutorRepository tutorRepository;
  private final StudentRepository studentRepository;
  private final SessionExtensionRepository sessionExtensionRepository;
  private final String configuredToday;

  public SessionService(
      TutoringSessionRepository sessionRepository,
      TutorRepository tutorRepository,
      StudentRepository studentRepository,
      SessionExtensionRepository sessionExtensionRepository,
      @Value("${tutorhub.today:2026-12-23}") String configuredToday) {
    this.sessionRepository = sessionRepository;
    this.tutorRepository = tutorRepository;
    this.studentRepository = studentRepository;
    this.sessionExtensionRepository = sessionExtensionRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  public List<Tutor> listTutors() {
    return tutorRepository.findAllByOrderByIdAsc();
  }

  public List<Student> listStudents() {
    return studentRepository.findAllByOrderByIdAsc();
  }

  public List<TutoringSession> listSessions(String statusFilter) {
    return listSessions(statusFilter, null);
  }

  public List<TutoringSession> listSessions(String statusFilter, String rawStudentId) {
    SessionStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = SessionStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }

    Long studentId = null;
    if (rawStudentId != null && !rawStudentId.isEmpty()) {
      studentId = parsePositiveId(rawStudentId, "studentId");
    }

    if (studentId != null && !studentRepository.existsById(studentId)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Student not found");
    }

    return sessionRepository.findFilteredOrdered(studentId, status);
  }

  private Long parsePositiveId(String rawId, String fieldName) {
    if (!rawId.matches("^\\d+$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a positive integer");
    }
    try {
      long parsed = Long.parseLong(rawId);
      if (parsed <= 0) {
        throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a positive integer");
      }
      return parsed;
    } catch (NumberFormatException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a positive integer");
    }
  }

  @Transactional
  public TutoringSession confirmSession(Long id) {
    TutoringSession session = sessionRepository.findById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Session not found"));
    if (session.getStatus() != SessionStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only pending sessions can be confirmed");
    }
    if (session.getSessionDate().isBefore(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot confirm a session in the past");
    }
    session.setStatus(SessionStatus.CONFIRMED);
    return sessionRepository.save(session);
  }

  public List<SessionExtension> listSessionExtensions(Long id) {
    if (!sessionRepository.existsById(id)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Session not found");
    }
    return sessionExtensionRepository.findBySessionIdOrderByCreatedAtAscIdAsc(id);
  }

  @Transactional
  public ExtendSessionResponse extendSession(Long id, ExtendSessionRequest request) {
    int extraHours = parseExtraHours(request);

    TutoringSession session = sessionRepository.findByIdForUpdate(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Session not found"));

    if (session.getStatus() != SessionStatus.PENDING && session.getStatus() != SessionStatus.CONFIRMED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only pending or confirmed sessions can be extended");
    }
    if (session.getSessionDate().isBefore(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot extend a session in the past");
    }
    if (session.getExtensionCount() >= MAX_EXTENSIONS) {
      throw new ApiException(HttpStatus.CONFLICT, "Session has reached the maximum of 2 extensions");
    }

    int currentEndHour = session.getStartTime().getHour() + session.getHours();
    int newEndHour = currentEndHour + extraHours;
    if (newEndHour > CLOSING_TIME.getHour()
        || (newEndHour == CLOSING_TIME.getHour() && session.getStartTime().getMinute() > 0)) {
      throw new ApiException(HttpStatus.CONFLICT, "Extended session cannot end after 21:00");
    }

    Student student = studentRepository.findByIdForUpdate(session.getStudent().getId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Student not found"));
    int currentWeeklyHours = bookedHoursInWeek(student.getId(), session.getSessionDate(), -1L);
    if (currentWeeklyHours + extraHours > student.getWeeklyHourLimit()) {
      throw new ApiException(HttpStatus.CONFLICT, "Student weekly hour limit exceeded");
    }

    LocalTime oldEndTime = session.getEndTime();
    LocalTime newEndTime = oldEndTime.plusHours(extraHours);
    long fee = calculateExtensionFee(oldEndTime, extraHours, session.getTutor().getHourlyRate());

    session.setHours(session.getHours() + extraHours);
    session.setExtensionCount(session.getExtensionCount() + 1);
    session.setExtensionFee(Math.toIntExact(session.getExtensionFee() + fee));
    TutoringSession savedSession = sessionRepository.save(session);

    SessionExtension extension = new SessionExtension();
    extension.setSession(savedSession);
    extension.setOldEndTime(oldEndTime);
    extension.setNewEndTime(newEndTime);
    extension.setExtraHours(extraHours);
    extension.setFee(fee);
    extension.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
    sessionExtensionRepository.save(extension);

    List<SessionExtension> history =
        sessionExtensionRepository.findBySessionIdOrderByCreatedAtAscIdAsc(savedSession.getId());
    return new ExtendSessionResponse(savedSession, fee, history);
  }

  private int parseStrictInt(JsonNode node, String fieldName) {
    if (!node.isIntegralNumber() || !node.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be an integer");
    }
    return node.asInt();
  }

  private int parseExtraHours(ExtendSessionRequest request) {
    if (request == null || request.getExtraHours() == null || request.getExtraHours().isNull()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "extraHours is required");
    }
    int extraHours = parseStrictInt(request.getExtraHours(), "extraHours");
    if (extraHours != 1 && extraHours != 2) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "extraHours must be 1 or 2");
    }
    return extraHours;
  }

  private int parseOptionalNonNegativeInt(JsonNode node, String fieldName) {
    if (node == null || node.isNull()) {
      return 0;
    }
    int value = parseStrictInt(node, fieldName);
    if (value < 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " cannot be negative");
    }
    return value;
  }

  private Integer parseOptionalPositiveInt(JsonNode node, String fieldName) {
    if (node == null || node.isNull()) {
      return null;
    }
    int value = parseStrictInt(node, fieldName);
    if (value <= 0) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a positive integer");
    }
    return value;
  }

  @Transactional
  public CompleteSessionResponse completeSession(Long id, CompleteSessionRequest request) {
    int pointsUsed = parseOptionalNonNegativeInt(
        request == null ? null : request.getPointsUsed(), "pointsUsed");
    Integer requestedActualHours = parseOptionalPositiveInt(
        request == null ? null : request.getActualHours(), "actualHours");

    TutoringSession session = sessionRepository.findByIdForUpdate(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Session not found"));

    if (requestedActualHours != null && requestedActualHours > session.getHours()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "actualHours cannot exceed session hours");
    }
    if (session.getStatus() != SessionStatus.CONFIRMED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only confirmed sessions can be completed");
    }
    LocalDate today = getToday();
    if (session.getSessionDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot complete a future session");
    }

    Student student = studentRepository.findByIdForUpdate(session.getStudent().getId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Student not found"));

    long totalAmount = (long) session.getPrice() + (long) session.getExtensionFee();
    int maxPointsAllowed = (int) ((totalAmount * MAX_POINTS_USAGE_PERCENT) / 100L / POINT_VALUE_VND);
    if (pointsUsed > maxPointsAllowed) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          "pointsUsed exceeds maximum allowed 30% (" + maxPointsAllowed + " points)");
    }
    if (pointsUsed > student.getPoints()) {
      throw new ApiException(HttpStatus.CONFLICT, "Insufficient student points");
    }

    long paidAmount = totalAmount - (long) pointsUsed * POINT_VALUE_VND;
    int pointsEarned = (int) (paidAmount / POINTS_EARNED_STEP_VND);
    int newStudentPoints = student.getPoints() - pointsUsed + pointsEarned;
    int actualHours = requestedActualHours != null ? requestedActualHours : session.getHours();

    student.setPoints(newStudentPoints);
    Student savedStudent = studentRepository.save(student);

    session.setStudent(savedStudent);
    session.setStatus(SessionStatus.COMPLETED);
    session.setActualHours(actualHours);
    session.setPointsUsed(pointsUsed);
    session.setPaidAmount(Math.toIntExact(paidAmount));
    session.setPointsEarned(pointsEarned);
    session.setCompletedDate(today);
    TutoringSession savedSession = sessionRepository.save(session);

    return new CompleteSessionResponse(savedSession, savedStudent);
  }

  public SessionReportResponse getSessionReport(String rawFrom, String rawTo) {
    LocalDate fromDate = parseStrictDate(rawFrom, "from");
    LocalDate toDate = parseStrictDate(rawTo, "to");
    if (fromDate.isAfter(toDate)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from date must not be after to date");
    }

    List<TutoringSession> sessions = sessionRepository.findBySessionDateBetween(fromDate, toDate);
    long completedCount = sessions.stream()
        .filter(s -> s.getStatus() == SessionStatus.COMPLETED)
        .count();
    long cancelledCount = sessions.stream()
        .filter(s -> s.getStatus() == SessionStatus.CANCELLED)
        .count();
    long totalClosed = completedCount + cancelledCount;
    int cancelRate = totalClosed == 0
        ? 0
        : BigDecimal.valueOf(cancelledCount)
            .multiply(BigDecimal.valueOf(100))
            .divide(BigDecimal.valueOf(totalClosed), 0, RoundingMode.HALF_UP)
            .intValue();
    long revenue = sessions.stream()
        .filter(s -> s.getStatus() == SessionStatus.COMPLETED)
        .mapToLong(TutoringSession::getPaidAmount)
        .sum();

    return new SessionReportResponse(
        fromDate.toString(),
        toDate.toString(),
        completedCount,
        cancelledCount,
        cancelRate,
        revenue);
  }

  private long calculateExtensionFee(LocalTime oldEndTime, int extraHours, int hourlyRate) {
    long totalFee = 0L;
    for (int i = 0; i < extraHours; i++) {
      LocalTime hourStart = oldEndTime.plusHours(i);
      if (hourStart.isBefore(EVENING_SURCHARGE_START)) {
        totalFee += hourlyRate;
      } else {
        totalFee += ((long) hourlyRate * EVENING_SURCHARGE_PERCENT) / 100L;
      }
    }
    return totalFee;
  }

  /** Hours of the student's sessions (not CANCELLED) in the Monday-Sunday week of the given date. */
  private int bookedHoursInWeek(Long studentId, LocalDate date, Long ignoredSessionId) {
    LocalDate weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    LocalDate weekEnd = weekStart.plusDays(6);
    return sessionRepository
        .findByStudentIdAndSessionDateBetweenAndStatusNot(studentId, weekStart, weekEnd, SessionStatus.CANCELLED)
        .stream()
        .filter(s -> !s.getId().equals(ignoredSessionId))
        .mapToInt(TutoringSession::getHours)
        .sum();
  }

  public TutoringSession createSession(CreateSessionRequest request) {
    if (request == null || request.getTutorId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "tutorId is required");
    }
    if (request.getStudentId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "studentId is required");
    }
    Tutor tutor = tutorRepository.findById(request.getTutorId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tutor not found"));
    Student student = studentRepository.findById(request.getStudentId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Student not found"));
    LocalDate sessionDate = parseStrictDate(request.getSessionDate(), "sessionDate");
    if (sessionDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "sessionDate cannot be in the past");
    }
    String rawStart = request.getStartTime();
    if (rawStart == null || !rawStart.matches("^\\d{2}:00$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "startTime must be a whole hour HH:00");
    }
    LocalTime startTime;
    try {
      startTime = LocalTime.parse(rawStart);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "startTime is not a valid time");
    }
    Integer hours = request.getHours();
    if (hours == null || hours < 1 || hours > MAX_BOOKED_HOURS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "hours must be 1, 2 or 3");
    }
    if (startTime.isBefore(OPENING_TIME) || startTime.getHour() + hours > CLOSING_TIME.getHour()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "A session must be between 08:00 and 21:00");
    }
    if (!sessionRepository.findByTutorIdAndSessionDateAndStatusNot(
        tutor.getId(), sessionDate, SessionStatus.CANCELLED).isEmpty()) {
      throw new ApiException(HttpStatus.CONFLICT, "Tutor already has a session on this date");
    }
    if (!sessionRepository.findByStudentIdAndSessionDateAndStatusNot(
        student.getId(), sessionDate, SessionStatus.CANCELLED).isEmpty()) {
      throw new ApiException(HttpStatus.CONFLICT, "Student already has a session on this date");
    }
    if (bookedHoursInWeek(student.getId(), sessionDate, -1L) + hours > student.getWeeklyHourLimit()) {
      throw new ApiException(HttpStatus.CONFLICT, "Student weekly hour limit exceeded");
    }

    TutoringSession session = new TutoringSession();
    session.setTutor(tutor);
    session.setStudent(student);
    session.setSessionDate(sessionDate);
    session.setStartTime(startTime);
    session.setHours(hours);
    session.setPrice(hours * tutor.getHourlyRate());
    session.setStatus(SessionStatus.PENDING);
    return sessionRepository.save(session);
  }
}
