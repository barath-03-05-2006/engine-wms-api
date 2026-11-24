package com.enginewms.repo;

import com.enginewms.model.Slot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SlotRepository extends JpaRepository<Slot, Long> {
    Optional<Slot> findByCode(String code);
    List<Slot> findAllByOrderByRowLabelAscColNoAsc();
    List<Slot> findBySerialNoIsNullOrderByRowLabelAscColNoAsc();
    Optional<Slot> findBySerialNo(String serialNo);
}
