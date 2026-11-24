package com.enginewms.repo;

import com.enginewms.model.Engine;
import com.enginewms.model.EngineStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EngineRepository extends JpaRepository<Engine, Long> {
    Optional<Engine> findBySerialNoIgnoreCase(String serialNo);
    List<Engine> findByStatus(EngineStatus status);

    @Query("select e from Engine e where lower(e.serialNo) like lower(concat('%', :q, '%')) order by e.serialNo")
    List<Engine> search(@Param("q") String q);
}
