package com.tutorhub.dto;

public class SessionReportResponse {
  private final String from;
  private final String to;
  private final long completedCount;
  private final long cancelledCount;
  private final int cancelRate;
  private final long revenue;

  public SessionReportResponse(
      String from,
      String to,
      long completedCount,
      long cancelledCount,
      int cancelRate,
      long revenue) {
    this.from = from;
    this.to = to;
    this.completedCount = completedCount;
    this.cancelledCount = cancelledCount;
    this.cancelRate = cancelRate;
    this.revenue = revenue;
  }

  public String getFrom() {
    return from;
  }

  public String getTo() {
    return to;
  }

  public long getCompletedCount() {
    return completedCount;
  }

  public long getCancelledCount() {
    return cancelledCount;
  }

  public int getCancelRate() {
    return cancelRate;
  }

  public long getRevenue() {
    return revenue;
  }
}
