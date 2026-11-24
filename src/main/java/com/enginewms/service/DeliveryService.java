package com.enginewms.service;

import com.enginewms.config.ApiException;
import com.enginewms.dto.Dtos.*;
import com.enginewms.model.*;
import com.enginewms.repo.DeliveryItemRepository;
import com.enginewms.repo.EngineRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DeliveryService {
    private final DeliveryItemRepository items;
    private final EngineRepository engines;
    private final WarehouseService warehouse;

    /** Today's queue in FIFO order (oldest stored engine first); dispatched engines go to the bottom. */
    @Transactional(readOnly = true)
    public List<DeliveryView> today() {
        List<DeliveryView> out = new ArrayList<>();
        for (DeliveryItem d : items.findByDeliveryDateOrderByCreatedAtAsc(LocalDate.now())) {
            Engine e = engines.findBySerialNoIgnoreCase(d.getSerialNo()).orElse(null);
            String slot = e != null && e.getSlotCode() != null ? e.getSlotCode() : d.getLastSlot();
            int blockers = d.getStatus() == DeliveryStatus.DISPATCHED ? 0 : warehouse.blockerCount(e == null ? null : e.getSlotCode());
            out.add(new DeliveryView(d.getId(), d.getSerialNo(), e == null ? null : e.getPartNo(), d.getStatus().name(),
                    slot, WarehouseService.location(slot), d.getZone(), d.getPriority(),
                    e == null ? null : e.getStoredAt(), d.getMarkedBy(), blockers));
        }
        out.sort(Comparator
                .comparing((DeliveryView v) -> "DISPATCHED".equals(v.status()))
                .thenComparing(DeliveryView::storedAt, Comparator.nullsLast(Comparator.naturalOrder())));
        return out;
    }

    /** @return ADDED, DUPLICATE or NOT_FOUND */
    @Transactional
    public String add(String rawSerial, String zone, String priority, String user) {
        String sn = rawSerial == null ? "" : rawSerial.trim().toUpperCase();
        if (sn.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Engine ID is required");
        Engine e = engines.findBySerialNoIgnoreCase(sn).filter(x -> x.getStatus() == EngineStatus.STORED).orElse(null);
        LocalDate today = LocalDate.now();
        Optional<DeliveryItem> existing = items.findByDeliveryDateAndSerialNoIgnoreCase(today, sn);
        if (existing.isPresent()) {
            DeliveryItem d = existing.get();
            if (d.getStatus() == DeliveryStatus.NOT_FOUND && e != null) {
                d.setStatus(DeliveryStatus.PENDING);
                d.setLastSlot(e.getSlotCode());
                items.save(d);
                return "ADDED";
            }
            return "DUPLICATE";
        }
        DeliveryItem d = new DeliveryItem();
        d.setSerialNo(sn);
        d.setDeliveryDate(today);
        d.setZone(blankToNull(zone));
        d.setPriority(blankToNull(priority));
        d.setAddedBy(user);
        d.setCreatedAt(LocalDateTime.now());
        d.setStatus(e == null ? DeliveryStatus.NOT_FOUND : DeliveryStatus.PENDING);
        d.setLastSlot(e == null ? null : e.getSlotCode());
        items.save(d);
        return e == null ? "NOT_FOUND" : "ADDED";
    }

    @Transactional
    public void remove(Long id) {
        DeliveryItem d = items.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Queue entry not found"));
        if (d.getStatus() == DeliveryStatus.DISPATCHED) {
            throw new ApiException(HttpStatus.CONFLICT, "This engine is already dispatched");
        }
        items.delete(d);
    }

    /** UPDATE DASHBOARD: pending entries become target retrievals (red). */
    @Transactional
    public ConfirmResult confirm(String user) {
        int n = 0;
        for (DeliveryItem d : items.findByDeliveryDateOrderByCreatedAtAsc(LocalDate.now())) {
            if (d.getStatus() == DeliveryStatus.PENDING) {
                d.setStatus(DeliveryStatus.MARKED);
                d.setMarkedBy(user);
                items.save(d);
                n++;
            }
        }
        return new ConfirmResult(n);
    }

    /** Forklift operators may only dispatch engines the supervisor has confirmed. */
    @Transactional
    public DispatchResult dispatch(String serial, String operator, boolean supervisor) {
        if (!supervisor) {
            DeliveryItem d = items.findByDeliveryDateAndSerialNoIgnoreCase(LocalDate.now(), serial.trim())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "Engine is not on today's delivery list"));
            if (d.getStatus() != DeliveryStatus.MARKED) {
                throw new ApiException(HttpStatus.FORBIDDEN, "Supervisor has not confirmed this engine yet");
            }
        }
        return warehouse.dispatch(serial, operator);
    }

    @Transactional
    public UploadResult upload(MultipartFile file, String user) {
        if (file == null || file.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Choose an Excel file first");
        List<String[]> rows = new ArrayList<>(); // serial, zone, priority
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        try {
            if (name.endsWith(".csv")) readCsv(file, rows); else readExcel(file, rows);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Could not read the file. Upload an .xlsx file with an Engine ID column.");
        }
        int added = 0, dup = 0;
        List<String> notFound = new ArrayList<>();
        for (String[] r : rows) {
            String res = add(r[0], r[1], r[2], user);
            switch (res) {
                case "ADDED" -> added++;
                case "DUPLICATE" -> dup++;
                default -> notFound.add(r[0].trim().toUpperCase());
            }
        }
        return new UploadResult(added, dup, notFound.size(), notFound);
    }

    private void readExcel(MultipartFile file, List<String[]> rows) throws IOException {
        try (Workbook wb = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter();
            int idCol = -1, zoneCol = -1, prioCol = -1, start = 0;
            for (int r = 0; r <= Math.min(sheet.getLastRowNum(), 5) && idCol < 0; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                for (Cell c : row) {
                    String h = fmt.formatCellValue(c).trim().toLowerCase().replace("_", " ");
                    if (h.equals("engine id") || h.equals("serial no") || h.equals("serial") || h.equals("serial number") || h.equals("engine serial")) idCol = c.getColumnIndex();
                    else if (h.equals("zone")) zoneCol = c.getColumnIndex();
                    else if (h.equals("priority")) prioCol = c.getColumnIndex();
                }
                if (idCol >= 0) start = r + 1;
            }
            if (idCol < 0) { idCol = 0; start = 0; }
            for (int r = start; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                String id = cell(row, idCol, fmt);
                if (id.isEmpty()) continue;
                rows.add(new String[]{id, cell(row, zoneCol, fmt), cell(row, prioCol, fmt)});
            }
        }
    }

    private void readCsv(MultipartFile file, List<String[]> rows) throws IOException {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean first = true;
            while ((line = br.readLine()) != null) {
                String[] p = line.split(",", -1);
                String id = p.length > 0 ? p[0].trim() : "";
                if (first) {
                    first = false;
                    String h = id.toLowerCase();
                    if (h.contains("engine") || h.contains("serial")) continue;
                }
                if (id.isEmpty()) continue;
                rows.add(new String[]{id, p.length > 1 ? p[1].trim() : "", p.length > 2 ? p[2].trim() : ""});
            }
        }
    }

    private String cell(Row row, int col, DataFormatter fmt) {
        if (col < 0) return "";
        Cell c = row.getCell(col);
        return c == null ? "" : fmt.formatCellValue(c).trim();
    }

    private String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}
