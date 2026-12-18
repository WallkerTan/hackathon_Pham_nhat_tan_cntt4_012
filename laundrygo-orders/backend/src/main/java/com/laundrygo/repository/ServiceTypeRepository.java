package com.laundrygo.repository;

import com.laundrygo.model.ServiceCode;
import com.laundrygo.model.ServiceType;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ServiceTypeRepository extends JpaRepository<ServiceType, Long> {
  List<ServiceType> findAllByOrderByIdAsc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<ServiceType> findByCode(ServiceCode code);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select s from ServiceType s where s.id = :id")
  Optional<ServiceType> findLockedById(Long id);
}
