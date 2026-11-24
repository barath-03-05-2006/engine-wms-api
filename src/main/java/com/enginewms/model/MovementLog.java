package com.enginewms.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "movement_logs", indexes = {
        @Index(name = "idx_log_time", columnList = "createdAt"),
        @Index(name = "idx_log_serial", columnList = "serialNo")})
@Getter @Setter @NoArgsConstructor
public class MovementLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String serialNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventType eventType;

    @Column(length = 10)
    private String fromSlot;

    @Column(length = 10)
    private String toSlot;

    private Double posX;
    private Double posY;

    @Column(length = 60)
    private String operator;

    @Column(length = 255)
    private String note;

    private LocalDateTime createdAt;
}
