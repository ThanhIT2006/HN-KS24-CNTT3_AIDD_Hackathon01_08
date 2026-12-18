package com.tutorhub.repository;

import com.tutorhub.model.SessionExtension;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionExtensionRepository extends JpaRepository<SessionExtension, Long> {
  List<SessionExtension> findBySessionIdOrderByCreatedAtAscIdAsc(Long sessionId);
}
