package com.enginewms.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "engines", indexes = @Index(name = "idx_engine_slot", columnList = "slotCode"))
@Getter @Setter @NoArgsConstructor
public class Engine {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String serialNo;

    @Column(length = 40)
    private String partNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EngineStatus status = EngineStatus.IN_TRANSIT;

    @Column(length = 10)
    private String slotCode;

    /** First time the engine was stored. Kept on relocation so FIFO order is preserved. */
    private LocalDateTime storedAt;
    private LocalDateTime dispatchedAt;
}
