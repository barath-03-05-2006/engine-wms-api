package com.enginewms.repo;

import com.enginewms.model.MovementLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovementLogRepository extends JpaRepository<MovementLog, Long> {
    List<MovementLog> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);
}
