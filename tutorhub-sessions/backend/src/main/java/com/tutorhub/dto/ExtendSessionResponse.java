package com.tutorhub.dto;

import com.tutorhub.model.SessionExtension;
import com.tutorhub.model.TutoringSession;
import java.util.List;

public class ExtendSessionResponse {
  private final TutoringSession session;
  private final long fee;
  private final List<SessionExtension> history;

  public ExtendSessionResponse(TutoringSession session, long fee, List<SessionExtension> history) {
    this.session = session;
    this.fee = fee;
    this.history = history;
  }

  public TutoringSession getSession() {
    return session;
  }

  public long getFee() {
    return fee;
  }

  public List<SessionExtension> getHistory() {
    return history;
  }
}
