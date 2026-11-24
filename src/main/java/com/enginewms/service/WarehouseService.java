package com.enginewms.service;

import com.enginewms.config.ApiException;
import com.enginewms.dto.Dtos.*;
import com.enginewms.model.*;
import com.enginewms.repo.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class WarehouseService {
    private final SlotRepository slots;
    private final EngineRepository engines;
    private final DeliveryItemRepository deliveries;
    private final MovementLogRepository logs;

    @Value("${wms.layout.cell-width}") private double cellWidth;
    @Value("${wms.layout.cell-height}") private double cellHeight;
    @Value("${wms.layout.cols}") private int layoutCols;
    @Value("${wms.layout.rows}") private int layoutRows;
    @Value("${wms.default-part-no}") private String defaultPartNo;

    // ---------- helpers ----------
    public static String location(String slotCode) {
        if (slotCode == null || slotCode.length() < 2) return null;
        return slotCode.charAt(0) + "-" + slotCode.substring(1);
    }

    public Engine findEngine(String serial) {
        return engines.findBySerialNoIgnoreCase(serial.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Engine " + serial + " is not in the system"));
    }

    private void log(String serial, EventType type, String from, String to, Double x, Double y, String operator, String note) {
        MovementLog l = new MovementLog();
        l.setSerialNo(serial);
        l.setEventType(type);
        l.setFromSlot(from);
        l.setToSlot(to);
        l.setPosX(x);
        l.setPosY(y);
        l.setOperator(operator);
        l.setNote(note);
        l.setCreatedAt(LocalDateTime.now());
        logs.save(l);
    }

    private void freeSlot(String code, String serial, LocalDateTime now) {
        if (code == null) return;
        slots.findByCode(code).ifPresent(s -> {
            if (serial.equalsIgnoreCase(s.getSerialNo())) {
                s.setSerialNo(null);
                s.setUpdatedAt(now);
                slots.save(s);
            }
        });
    }

    // ---------- grid ----------
    @Transactional(readOnly = true)
    public GridView grid() {
        List<Slot> all = slots.findAllByOrderByRowLabelAscColNoAsc();
        Map<String, String> partBySerial = new HashMap<>();
        for (Engine e : engines.findByStatus(EngineStatus.STORED)) {
            partBySerial.put(e.getSerialNo().toUpperCase(), e.getPartNo());
        }
        Map<String, DeliveryStatus> queue = new HashMap<>();
        int delivered = 0;
        for (DeliveryItem d : deliveries.findByDeliveryDateOrderByCreatedAtAsc(LocalDate.now())) {
            if (d.getStatus() == DeliveryStatus.DISPATCHED) delivered++;
            else queue.put(d.getSerialNo().toUpperCase(), d.getStatus());
        }
        LocalDateTime fresh = LocalDateTime.now().minusSeconds(15);
        List<String> rowLabels = new ArrayList<>();
        List<SlotView> views = new ArrayList<>();
        int occupied = 0, pending = 0, target = 0, maxCol = 0;
        for (Slot s : all) {
            if (!rowLabels.contains(s.getRowLabel())) rowLabels.add(s.getRowLabel());
            maxCol = Math.max(maxCol, s.getColNo());
            String status = "AVAILABLE";
            if (s.isOccupied()) {
                occupied++;
                status = "OCCUPIED";
                DeliveryStatus ds = queue.get(s.getSerialNo().toUpperCase());
                if (ds == DeliveryStatus.MARKED) { status = "TARGET"; target++; }
                else if (ds == DeliveryStatus.PENDING) { status = "PENDING"; pending++; }
            }
            boolean justUpdated = s.isOccupied() && s.getUpdatedAt() != null && s.getUpdatedAt().isAfter(fresh);
            views.add(new SlotView(s.getCode(), s.getRowLabel(), s.getColNo(), status, s.getSerialNo(),
                    s.isOccupied() ? partBySerial.get(s.getSerialNo().toUpperCase()) : null, justUpdated));
        }
        int total = all.size();
        int pct = total == 0 ? 0 : Math.round(occupied * 100f / total);
        return new GridView(rowLabels, maxCol, views,
                new GridStats(total, occupied, total - occupied, pending, target, delivered, pct),
                new Layout(layoutRows, layoutCols, cellWidth, cellHeight));
    }

    // ---------- engines & logs ----------
    public EngineView view(Engine e) {
        return new EngineView(e.getSerialNo(), e.getPartNo(), e.getStatus().name(), e.getSlotCode(),
                location(e.getSlotCode()), e.getStoredAt(), e.getDispatchedAt());
    }

    @Transactional(readOnly = true)
    public List<EngineView> searchEngines(String q) {
        return engines.search(q == null ? "" : q.trim()).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public EngineView engine(String serial) { return view(findEngine(serial)); }

    @Transactional(readOnly = true)
    public List<LogView> logs(int limit) {
        int size = Math.max(1, Math.min(limit, 500));
        return logs.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, size)).stream()
                .map(l -> new LogView(l.getId(), l.getSerialNo(), l.getEventType().name(), l.getFromSlot(), l.getToSlot(),
                        l.getPosX(), l.getPosY(), l.getOperator(), l.getNote(), l.getCreatedAt()))
                .toList();
    }

    // ---------- placement ----------
    @Transactional(readOnly = true)
    public SuggestionView suggest() {
        Slot s = slots.findBySerialNoIsNullOrderByRowLabelAscColNoAsc().stream().findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Storage is full"));
        return new SuggestionView(s.getCode(), location(s.getCode()));
    }

    /** Store (or relocate) an engine in a slot. eventType null = INTAKE for a new placement, RELOCATE for a move. */
    @Transactional
    public Engine place(String serial, String partNo, String slotCode, String operator, Double x, Double y, EventType eventType) {
        final String sn = serial.trim().toUpperCase();
        Slot target;
        if (slotCode == null || slotCode.isBlank()) {
            target = slots.findBySerialNoIsNullOrderByRowLabelAscColNoAsc().stream().findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Storage is full"));
        } else {
            target = slots.findByCode(slotCode.trim().toUpperCase())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Unknown slot " + slotCode));
        }
        if (target.isOccupied() && !sn.equalsIgnoreCase(target.getSerialNo())) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Slot " + location(target.getCode()) + " already holds " + target.getSerialNo());
        }
        LocalDateTime now = LocalDateTime.now();
        Engine e = engines.findBySerialNoIgnoreCase(sn).orElse(null);
        if (e == null) {
            e = new Engine();
            e.setSerialNo(sn);
            e.setPartNo(partNo == null || partNo.isBlank() ? defaultPartNo : partNo.trim().toUpperCase());
        } else if ((e.getPartNo() == null || e.getPartNo().isBlank()) && partNo != null && !partNo.isBlank()) {
            e.setPartNo(partNo.trim().toUpperCase());
        }
        String from = e.getSlotCode();
        if (from != null && !from.equals(target.getCode())) freeSlot(from, sn, now);

        target.setSerialNo(sn);
        target.setUpdatedAt(now);
        slots.save(target);

        if (e.getStatus() == EngineStatus.DISPATCHED || e.getStoredAt() == null) e.setStoredAt(now);
        e.setStatus(EngineStatus.STORED);
        e.setSlotCode(target.getCode());
        e.setDispatchedAt(null);
        engines.save(e);

        EventType type = eventType != null ? eventType : (from == null ? EventType.INTAKE : EventType.RELOCATE);
        log(sn, type, from, target.getCode(), x, y, operator, null);
        return e;
    }

    /** Forklift lifted the engine: registers a new engine, frees its slot, marks it in transit. */
    @Transactional
    public Engine pickup(String serial, String operator, Double x, Double y) {
        final String sn = serial.trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        Engine e = engines.findBySerialNoIgnoreCase(sn).orElse(null);
        boolean isNew = e == null;
        if (isNew) {
            e = new Engine();
            e.setSerialNo(sn);
            e.setPartNo(defaultPartNo);
        }
        String from = e.getSlotCode();
        freeSlot(from, sn, now);
        e.setSlotCode(null);
        e.setStatus(EngineStatus.IN_TRANSIT);
        engines.save(e);
        log(sn, EventType.PICKUP, from, null, x, y, operator, isNew ? "New engine registered from barcode" : null);
        return e;
    }

    // ---------- retrieval ----------
    /**
     * Engines leave through the bottom of the grid (towards row H), so the engines in front of a target are
     * the occupied slots in the same column in later rows. They are returned closest-to-exit first,
     * which is the order they must be moved.
     */
    private List<Slot> blockersOf(Slot target) {
        return slots.findAllByOrderByRowLabelAscColNoAsc().stream()
                .filter(Slot::isOccupied)
                .filter(s -> s.getColNo() == target.getColNo() && s.getRowLabel().compareTo(target.getRowLabel()) > 0)
                .sorted(Comparator.comparing(Slot::getRowLabel).reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public int blockerCount(String slotCode) {
        if (slotCode == null) return 0;
        return slots.findByCode(slotCode).map(s -> blockersOf(s).size()).orElse(0);
    }

    private Map<Slot, Slot> allocate(List<Slot> blockers, Slot target) {
        List<Slot> all = slots.findAllByOrderByRowLabelAscColNoAsc();
        Set<String> leaving = new HashSet<>();
        leaving.add(target.getCode());
        blockers.forEach(b -> leaving.add(b.getCode()));

        List<Slot> free = new ArrayList<>(slots.findBySerialNoIsNullOrderByRowLabelAscColNoAsc());
        // a free slot below the target in the same column would sit in the exit path and block it again
        free.removeIf(s -> s.getColNo() == target.getColNo() && s.getRowLabel().compareTo(target.getRowLabel()) > 0);

        // prefer slots that block the fewest engines (engines behind them in the same column)
        Map<String, Long> blocksCount = new HashMap<>();
        for (Slot f : free) {
            long n = all.stream()
                    .filter(Slot::isOccupied)
                    .filter(o -> o.getColNo() == f.getColNo() && o.getRowLabel().compareTo(f.getRowLabel()) < 0)
                    .filter(o -> !leaving.contains(o.getCode()))
                    .count();
            blocksCount.put(f.getCode(), n);
        }
        free.sort(Comparator.comparingLong((Slot s) -> blocksCount.get(s.getCode()))
                .thenComparing(Slot::getRowLabel)
                .thenComparingInt(Slot::getColNo));

        Map<Slot, Slot> moves = new LinkedHashMap<>();
        Iterator<Slot> it = free.iterator();
        for (Slot b : blockers) {
            if (!it.hasNext()) throw new ApiException(HttpStatus.CONFLICT, "No free slot to move blocking engine " + b.getSerialNo());
            moves.put(b, it.next());
        }
        return moves;
    }

    private Slot storedSlot(Engine e) {
        if (e.getStatus() != EngineStatus.STORED || e.getSlotCode() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "Engine " + e.getSerialNo() + " is not in storage (" + e.getStatus() + ")");
        }
        return slots.findByCode(e.getSlotCode()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Slot missing"));
    }

    @Transactional(readOnly = true)
    public RetrievalPlan plan(String serial) {
        Engine e = findEngine(serial);
        Slot t = storedSlot(e);
        List<BlockerView> list = new ArrayList<>();
        for (Map.Entry<Slot, Slot> m : allocate(blockersOf(t), t).entrySet()) {
            list.add(new BlockerView(m.getKey().getSerialNo(), m.getKey().getCode(), m.getValue().getCode()));
        }
        return new RetrievalPlan(e.getSerialNo(), t.getCode(), location(t.getCode()), list);
    }

    /** Clears blocking engines into free slots, lifts the target engine and frees its slot. */
    @Transactional
    public DispatchResult dispatch(String serial, String operator) {
        Engine e = findEngine(serial);
        Slot t = storedSlot(e);
        final String sn = e.getSerialNo();
        LocalDateTime now = LocalDateTime.now();

        List<BlockerView> done = new ArrayList<>();
        for (Map.Entry<Slot, Slot> m : allocate(blockersOf(t), t).entrySet()) {
            Slot src = m.getKey(), dst = m.getValue();
            String bs = src.getSerialNo();
            Engine be = engines.findBySerialNoIgnoreCase(bs)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Engine " + bs + " missing"));
            dst.setSerialNo(bs);
            dst.setUpdatedAt(now);
            src.setSerialNo(null);
            src.setUpdatedAt(now);
            slots.save(dst);
            slots.save(src);
            be.setSlotCode(dst.getCode());
            engines.save(be);
            log(bs, EventType.RELOCATE, src.getCode(), dst.getCode(), null, null, operator, "Cleared blocking engine for " + sn);
            done.add(new BlockerView(bs, src.getCode(), dst.getCode()));
        }

        String from = t.getCode();
        t.setSerialNo(null);
        t.setUpdatedAt(now);
        slots.save(t);
        e.setStatus(EngineStatus.DISPATCHED);
        e.setSlotCode(null);
        e.setDispatchedAt(now);
        engines.save(e);
        log(sn, EventType.DISPATCH, from, null, null, null, operator, "Staged for packaging");

        deliveries.findByDeliveryDateAndSerialNoIgnoreCase(LocalDate.now(), sn).ifPresent(d -> {
            d.setStatus(DeliveryStatus.DISPATCHED);
            d.setDispatchedAt(now);
            d.setLastSlot(from);
            deliveries.save(d);
        });
        return new DispatchResult(sn, from, done);
    }

    // ---------- UWB coordinates ----------
    public String slotForPosition(double x, double y) {
        int col = (int) Math.floor(x / cellWidth) + 1;
        int row = (int) Math.floor(y / cellHeight);
        if (x < 0 || y < 0 || col < 1 || col > layoutCols || row < 0 || row >= layoutRows) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    String.format("Position (%.1f, %.1f) m is outside the storage area", x, y));
        }
        return "" + (char) ('A' + row) + col;
    }
}