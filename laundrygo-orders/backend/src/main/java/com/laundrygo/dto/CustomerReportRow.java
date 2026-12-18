package com.laundrygo.dto;

public record CustomerReportRow(Long customerId, String customerName, long orderCount,
    long lateOrderCount, long totalAmount) {
  public CustomerReportRow add(boolean late, long amount) {
    return new CustomerReportRow(customerId, customerName, orderCount + 1,
        lateOrderCount + (late ? 1 : 0), totalAmount + amount);
  }
}
