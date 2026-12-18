package com.laundrygo.repository;

import com.laundrygo.model.LaundryOrder;
import com.laundrygo.model.OrderStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LaundryOrderRepository extends JpaRepository<LaundryOrder, Long> {
  List<LaundryOrder> findAllByOrderByIdAsc();

  List<LaundryOrder> findByStatusAndPickedUpDateBetween(OrderStatus status, LocalDate from, LocalDate to);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from LaundryOrder o where o.id = :id")
  Optional<LaundryOrder> findLockedById(Long id);

  List<LaundryOrder> findByServiceTypeIdAndWashDateAndStatusNot(Long serviceTypeId, LocalDate washDate, OrderStatus status);
}
