package com.enginewms.repo;

import com.enginewms.model.DeliveryItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface DeliveryItemRepository extends JpaRepository<DeliveryItem, Long> {
    List<DeliveryItem> findByDeliveryDateOrderByCreatedAtAsc(LocalDate date);
    Optional<DeliveryItem> findByDeliveryDateAndSerialNoIgnoreCase(LocalDate date, String serialNo);
}
