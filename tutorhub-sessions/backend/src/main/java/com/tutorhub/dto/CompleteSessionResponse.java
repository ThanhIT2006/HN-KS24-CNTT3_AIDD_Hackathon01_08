package com.tutorhub.dto;

import com.tutorhub.model.Student;
import com.tutorhub.model.TutoringSession;

public class CompleteSessionResponse {
  private final TutoringSession session;
  private final Student student;

  public CompleteSessionResponse(TutoringSession session, Student student) {
    this.session = session;
    this.student = student;
  }

  public TutoringSession getSession() {
    return session;
  }

  public Student getStudent() {
    return student;
  }
}
