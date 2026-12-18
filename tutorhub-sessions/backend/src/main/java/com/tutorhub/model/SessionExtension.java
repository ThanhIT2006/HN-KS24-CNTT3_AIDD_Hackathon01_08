package com.tutorhub.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "session_extensions")
public class SessionExtension {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @JsonIgnore
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "session_id", nullable = false,
      foreignKey = @ForeignKey(name = "fk_session_extensions_session"))
  private TutoringSession session;

  @JsonFormat(pattern = "HH:mm")
  @Column(name = "old_end_time", nullable = false)
  private LocalTime oldEndTime;

  @JsonFormat(pattern = "HH:mm")
  @Column(name = "new_end_time", nullable = false)
  private LocalTime newEndTime;

  @Column(name = "extra_hours", nullable = false)
  private int extraHours;

  @Column(nullable = false)
  private long fee;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }

  public TutoringSession getSession() { return session; }
  public void setSession(TutoringSession session) { this.session = session; }

  public LocalTime getOldEndTime() { return oldEndTime; }
  public void setOldEndTime(LocalTime oldEndTime) { this.oldEndTime = oldEndTime; }

  public LocalTime getNewEndTime() { return newEndTime; }
  public void setNewEndTime(LocalTime newEndTime) { this.newEndTime = newEndTime; }

  public int getExtraHours() { return extraHours; }
  public void setExtraHours(int extraHours) { this.extraHours = extraHours; }

  public long getFee() { return fee; }
  public void setFee(long fee) { this.fee = fee; }

  public LocalDateTime getCreatedAt() { return createdAt; }
  public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
