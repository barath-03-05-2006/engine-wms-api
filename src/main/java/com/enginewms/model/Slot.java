package com.enginewms.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "slots")
@Getter @Setter @NoArgsConstructor
public class Slot {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 10)
    private String code;

    @Column(nullable = false, length = 2)
    private String rowLabel;

    @Column(nullable = false)
    private int colNo;

    /** Serial of the engine in this slot, null when the slot is available. */
    @Column(length = 40)
    private String serialNo;

    private LocalDateTime updatedAt;

    public boolean isOccupied() { return serialNo != null; }
}
