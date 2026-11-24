package com.enginewms.config;

import com.enginewms.model.*;
import com.enginewms.repo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * First-run demo data matching the PPT: 8 rows (A-H) x 12 columns = 96 slots, rows A-F occupied (72 engines),
 * rows G-H available (24). Five engines from the delivery list sit at A-9, B-7, D-2, F-4 and C-3.
 */
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {
    private final UserRepository users;
    private final SlotRepository slots;
    private final EngineRepository engines;
    private final MovementLogRepository logs;
    private final PasswordEncoder encoder;

    @Value("${wms.demo-accounts:true}")
    private boolean demoAccounts;

    @Value("${WMS_INITIAL_ADMIN_PASSWORD:}")
    private String initialAdminPassword;

    @Override
    @Transactional
    public void run(String... args) {
        if (users.count() == 0 && demoAccounts) {
            user("supervisor1", "Supervisor@123", "Shift Supervisor", Role.SUPERVISOR);
            user("forklifter1", "Forklift@123", "Fork Lifter 1", Role.FORKLIFTER);
            user("admin", "Admin@123", "System Admin", Role.ADMIN);
        } else if (!demoAccounts && !initialAdminPassword.isBlank() && users.count() == 0) {
            user("admin", initialAdminPassword, "System Admin", Role.ADMIN);
        }
        if (slots.count() > 0) return;

        Map<String, String> special = Map.of(
                "A9", "TPHM106587", "B7", "TPHM106612", "D2", "TPHM106734", "F4", "TPHM106902", "C3", "TPHM107015");
        Map<String, LocalDateTime> specialDates = Map.of(
                "TPHM106587", LocalDateTime.of(2026, 7, 30, 9, 0),
                "TPHM106612", LocalDateTime.of(2026, 8, 6, 9, 0),
                "TPHM106734", LocalDateTime.of(2026, 8, 11, 9, 0),
                "TPHM106902", LocalDateTime.of(2026, 8, 19, 9, 0),
                "TPHM107015", LocalDateTime.of(2026, 8, 24, 9, 0));

        List<Slot> slotList = new ArrayList<>();
        List<Engine> engineList = new ArrayList<>();
        List<MovementLog> logList = new ArrayList<>();
        int idx = 0;
        for (char r = 'A'; r <= 'H'; r++) {
            for (int c = 1; c <= 12; c++) {
                Slot s = new Slot();
                s.setCode("" + r + c);
                s.setRowLabel("" + r);
                s.setColNo(c);
                if (r <= 'F') {
                    String serial = special.getOrDefault(s.getCode(), "TLHM" + (117681 + idx));
                    LocalDateTime at = specialDates.getOrDefault(serial, LocalDateTime.of(2026, 7, 1, 8, 0).plusHours(idx * 6L));
                    s.setSerialNo(serial);
                    s.setUpdatedAt(at);
                    Engine e = new Engine();
                    e.setSerialNo(serial);
                    e.setPartNo("A9M19800");
                    e.setStatus(EngineStatus.STORED);
                    e.setSlotCode(s.getCode());
                    e.setStoredAt(at);
                    engineList.add(e);
                    MovementLog l = new MovementLog();
                    l.setSerialNo(serial);
                    l.setEventType(EventType.INTAKE);
                    l.setToSlot(s.getCode());
                    l.setOperator("system");
                    l.setNote("Initial stock");
                    l.setCreatedAt(at);
                    logList.add(l);
                    idx++;
                }
                slotList.add(s);
            }
        }
        slots.saveAll(slotList);
        engines.saveAll(engineList);
        logs.saveAll(logList);
    }

    private void user(String username, String password, String fullName, Role role) {
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setPassword(encoder.encode(password));
        u.setFullName(fullName);
        u.setRole(role);
        users.save(u);
    }
}
