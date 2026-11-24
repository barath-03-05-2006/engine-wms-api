package com.enginewms.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "delivery_items", indexes = @Index(name = "idx_delivery_date", columnList = "deliveryDate"))
@Getter @Setter @NoArgsConstructor
public class DeliveryItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String serialNo;

    @Column(nullable = false)
    private LocalDate deliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DeliveryStatus status;

    @Column(length = 40)
    private String zone;

    @Column(length = 40)
    private String priority;

    @Column(length = 60)
    private String addedBy;

    /** Supervisor who confirmed the dispatch plan. */
    @Column(length = 60)
    private String markedBy;

    /** Slot the engine was stored in when it was queued / dispatched, kept for the printout. */
    @Column(length = 10)
    private String lastSlot;

    private LocalDateTime createdAt;
    private LocalDateTime dispatchedAt;
}
