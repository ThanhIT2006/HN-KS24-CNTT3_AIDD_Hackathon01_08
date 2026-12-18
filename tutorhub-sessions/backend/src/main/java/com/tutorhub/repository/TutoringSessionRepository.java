package com.tutorhub.repository;

import com.tutorhub.model.SessionStatus;
import com.tutorhub.model.TutoringSession;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TutoringSessionRepository extends JpaRepository<TutoringSession, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT s FROM TutoringSession s WHERE s.id = :id")
  Optional<TutoringSession> findByIdForUpdate(@Param("id") Long id);
  @Query("""
      SELECT s FROM TutoringSession s
      JOIN FETCH s.tutor
      JOIN FETCH s.student
      WHERE (:studentId IS NULL OR s.student.id = :studentId)
        AND (:status IS NULL OR s.status = :status)
      ORDER BY s.sessionDate DESC, s.startTime ASC, s.id ASC
      """)
  List<TutoringSession> findFilteredOrdered(
      @Param("studentId") Long studentId,
      @Param("status") SessionStatus status);

  List<TutoringSession> findByTutorIdAndSessionDateAndStatusNot(Long tutorId, LocalDate sessionDate, SessionStatus status);

  List<TutoringSession> findByStudentIdAndSessionDateAndStatusNot(Long studentId, LocalDate sessionDate, SessionStatus status);

  List<TutoringSession> findByStudentIdAndSessionDateBetweenAndStatusNot(
      Long studentId, LocalDate from, LocalDate to, SessionStatus status);

  List<TutoringSession> findBySessionDateBetween(LocalDate from, LocalDate to);
}
