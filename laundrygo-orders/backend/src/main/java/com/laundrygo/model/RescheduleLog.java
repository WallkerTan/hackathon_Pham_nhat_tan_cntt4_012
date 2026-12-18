package com.laundrygo.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "reschedule_logs")
public class RescheduleLog {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "order_id", nullable = false)
  private LaundryOrder order;

  @Column(nullable = false)
  private LocalDate oldWashDate;

  @Column(nullable = false)
  private LocalDate newWashDate;

  @Column(nullable = false)
  private int movedDays;

  @Column(nullable = false)
  private int fee;

  @Column(nullable = false)
  private LocalDate createdAt;

  protected RescheduleLog() {}

  public RescheduleLog(LaundryOrder order, LocalDate oldWashDate, LocalDate newWashDate,
      int movedDays, int fee, LocalDate createdAt) {
    this.order = order;
    this.oldWashDate = oldWashDate;
    this.newWashDate = newWashDate;
    this.movedDays = movedDays;
    this.fee = fee;
    this.createdAt = createdAt;
  }

  public Long getId() { return id; }
  @JsonIgnore
  public LaundryOrder getOrder() { return order; }
  public LocalDate getOldWashDate() { return oldWashDate; }
  public LocalDate getNewWashDate() { return newWashDate; }
  public int getMovedDays() { return movedDays; }
  public int getFee() { return fee; }
  public LocalDate getCreatedAt() { return createdAt; }
}
