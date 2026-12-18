package com.laundrygo.service;

import com.laundrygo.dto.CreateOrderRequest;
import com.laundrygo.dto.CustomerReportRow;
import com.laundrygo.dto.PickupOrderRequest;
import com.laundrygo.exception.ApiException;
import com.laundrygo.model.Customer;
import com.laundrygo.model.LaundryOrder;
import com.laundrygo.model.OrderStatus;
import com.laundrygo.model.PaymentMethod;
import com.laundrygo.model.RescheduleLog;
import com.laundrygo.model.ServiceCode;
import com.laundrygo.model.ServiceType;
import com.laundrygo.repository.CustomerRepository;
import com.laundrygo.repository.LaundryOrderRepository;
import com.laundrygo.repository.RescheduleLogRepository;
import com.laundrygo.repository.ServiceTypeRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {
  public static final int MIN_WEIGHT_KG = 1;
  public static final int MAX_WEIGHT_KG = 20;

  private final LaundryOrderRepository orderRepository;
  private final CustomerRepository customerRepository;
  private final ServiceTypeRepository serviceTypeRepository;
  private final String configuredToday;
  private final EntityManager entityManager;
  private final RescheduleLogRepository rescheduleLogs;

  public OrderService(
      LaundryOrderRepository orderRepository,
      CustomerRepository customerRepository,
      ServiceTypeRepository serviceTypeRepository,
      RescheduleLogRepository rescheduleLogs,
      EntityManager entityManager,
      @Value("${laundrygo.today:2026-12-22}") String configuredToday) {
    this.orderRepository = orderRepository;
    this.customerRepository = customerRepository;
    this.serviceTypeRepository = serviceTypeRepository;
    this.configuredToday = configuredToday;
    this.rescheduleLogs = rescheduleLogs;
    this.entityManager = entityManager;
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

  public List<ServiceType> listServiceTypes() {
    return serviceTypeRepository.findAllByOrderByIdAsc();
  }

  public List<Customer> listCustomers() {
    return customerRepository.findAllByOrderByIdAsc();
  }

  public List<LaundryOrder> listOrders(String statusFilter, String serviceFilter, String washDateFilter) {
    OrderStatus status = optionalEnum(OrderStatus.class, statusFilter, "status");
    ServiceCode service = optionalEnum(ServiceCode.class, serviceFilter, "serviceType");
    LocalDate date = washDateFilter == null || washDateFilter.isEmpty()
        ? null : parseStrictDate(washDateFilter, "washDate");
    return orderRepository.findAllByOrderByIdAsc().stream()
        .filter(order -> status == null || order.getStatus() == status)
        .filter(order -> service == null || order.getServiceType().getCode() == service)
        .filter(order -> date == null || order.getWashDate().equals(date))
        .toList();
  }

  private <T extends Enum<T>> T optionalEnum(Class<T> type, String value, String field) {
    if (value == null || value.isEmpty()) {
      return null;
    }
    try {
      return Enum.valueOf(type, value);
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid " + field);
    }
  }

  private LaundryOrder lockOrder(Long id) {
    return orderRepository.findLockedById(id)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
  }

  private void requireStatus(LaundryOrder order, OrderStatus status) {
    if (order.getStatus() != status) {
      throw new ApiException(HttpStatus.CONFLICT, "Order must be " + status);
    }
  }

  @Transactional
  public LaundryOrder markReady(Long id) {
    LaundryOrder order = lockOrder(id);
    requireStatus(order, OrderStatus.RECEIVED);
    if (order.getWashDate().isAfter(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Wash date has not arrived");
    }
    order.setStatus(OrderStatus.READY);
    order.setPickupDeadline(getToday().plusDays(2));
    return order;
  }

  @Transactional(readOnly = true)
  public List<RescheduleLog> history(Long id) {
    if (!orderRepository.existsById(id)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Order not found");
    }
    return rescheduleLogs.findByOrderIdOrderByIdAsc(id);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Map<String, ?> reschedule(Long id, String rawDate) {
    LaundryOrder order = lockOrder(id);
    requireStatus(order, OrderStatus.RECEIVED);
    LocalDate oldDate = order.getWashDate();
    LocalDate newDate = parseStrictDate(rawDate, "newWashDate");
    long days = ChronoUnit.DAYS.between(oldDate, newDate);
    if (days < 1 || days > 5) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Move the wash date forward by 1 to 5 days");
    }
    LocalDate today = getToday();
    if (!oldDate.isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Wash date has already arrived");
    }
    if (order.getRescheduleCount() >= 2) {
      throw new ApiException(HttpStatus.CONFLICT, "Order has already been rescheduled twice");
    }
    // Serialize bookings for the same service, including concurrent creates.
    ServiceType service = serviceTypeRepository.findLockedById(order.getServiceType().getId()).orElseThrow();
    if (exceedsCapacity(service, newDate, order.getWeightKg(), id)) {
      throw new ApiException(HttpStatus.CONFLICT, "Daily machine capacity is full on the new date");
    }

    int fee = (int) holdingFee(days);
    order.setWashDate(newDate);
    order.setRescheduleCount(order.getRescheduleCount() + 1);
    order.setRescheduleFee(order.getRescheduleFee() + fee);
    rescheduleLogs.save(new RescheduleLog(order, oldDate, newDate, (int) days, fee, today));
    return Map.of("order", order, "fee", fee, "history", rescheduleLogs.findByOrderIdOrderByIdAsc(id));
  }

  @Transactional
  public LaundryOrder pickup(Long id, PickupOrderRequest request) {
    LaundryOrder order = lockOrder(id);
    requireStatus(order, OrderStatus.READY);
    PaymentMethod method = optionalEnum(PaymentMethod.class,
        request == null ? null : request.paymentMethod(), "paymentMethod");
    if (method == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "paymentMethod must be CASH or CARD");
    }
    if (order.getPickupDeadline() == null) {
      throw new ApiException(HttpStatus.CONFLICT, "Order has no pickup deadline");
    }
    LocalDate today = getToday();
    long lateDays = Math.max(0, ChronoUnit.DAYS.between(order.getPickupDeadline(), today));
    int points = lateDays == 0 && !request.partialLoss() ? order.getWashFee() / 10_000 : 0;
    if (points > 0) {
      Customer customer = order.getCustomer();
      entityManager.refresh(customer, LockModeType.PESSIMISTIC_WRITE);
      customer.setPoints(customer.getPoints() + points);
    }

    order.setStorageFee((int) Math.min(order.getWashFee(), holdingFee(lateDays)));
    order.setPointsEarned(points);
    order.setPaymentMethod(method);
    order.setPartialLoss(request.partialLoss());
    order.setStatus(OrderStatus.PICKED_UP);
    order.setPickedUpDate(today);
    return order;
  }

  @Transactional(readOnly = true)
  public List<CustomerReportRow> customerReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from must be on or before to");
    }

    Map<Long, CustomerReportRow> rows = new TreeMap<>();
    for (LaundryOrder order : orderRepository.findByStatusAndPickedUpDateBetween(OrderStatus.PICKED_UP, from, to)) {
      Customer customer = order.getCustomer();
      CustomerReportRow row = rows.computeIfAbsent(customer.getId(),
          id -> new CustomerReportRow(id, customer.getName(), 0, 0, 0));
      boolean late = order.getPickupDeadline() != null && order.getPickedUpDate().isAfter(order.getPickupDeadline());
      long amount = (long) order.getWashFee() + order.getRescheduleFee() + order.getStorageFee();
      rows.put(customer.getId(), row.add(late, amount));
    }
    return List.copyOf(rows.values());
  }

  private long holdingFee(long days) {
    return days == 0 ? 0 : 6_000 + 9_000 * (days - 1);
  }

  /** Kilograms already booked for one service type on one wash day. CANCELLED orders do not use machines. */
  private int bookedKg(Long serviceTypeId, LocalDate washDate, Long ignoredOrderId) {
    return orderRepository.findByServiceTypeIdAndWashDateAndStatusNot(serviceTypeId, washDate, OrderStatus.CANCELLED)
        .stream()
        .filter(other -> !other.getId().equals(ignoredOrderId))
        .mapToInt(LaundryOrder::getWeightKg)
        .sum();
  }

  private boolean exceedsCapacity(ServiceType serviceType, LocalDate washDate, int weightKg, Long ignoredOrderId) {
    return bookedKg(serviceType.getId(), washDate, ignoredOrderId) + weightKg > serviceType.getDailyCapacityKg();
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public LaundryOrder createOrder(CreateOrderRequest request) {
    if (request == null || request.getCustomerId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerId is required");
    }
    ServiceCode code;
    try {
      code = ServiceCode.valueOf(String.valueOf(request.getServiceType()));
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "serviceType must be WASH_FOLD, DRY_CLEAN or BEDDING");
    }
    Integer weightKg = request.getWeightKg();
    if (weightKg == null || weightKg < MIN_WEIGHT_KG || weightKg > MAX_WEIGHT_KG) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "weightKg must be a whole number from 1 to 20");
    }
    LocalDate washDate = parseStrictDate(request.getWashDate(), "washDate");
    if (washDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "washDate cannot be in the past");
    }
    Customer customer = customerRepository.findById(request.getCustomerId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer not found"));
    ServiceType serviceType = serviceTypeRepository.findByCode(code)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service type not found"));
    if (exceedsCapacity(serviceType, washDate, weightKg, -1L)) {
      throw new ApiException(HttpStatus.CONFLICT, "Daily machine capacity of this service is full on that day");
    }

    LaundryOrder order = new LaundryOrder();
    order.setCustomer(customer);
    order.setServiceType(serviceType);
    order.setWeightKg(weightKg);
    order.setWashDate(washDate);
    order.setWashFee(weightKg * serviceType.getPricePerKg());
    order.setStatus(OrderStatus.RECEIVED);
    return orderRepository.save(order);
  }
}
