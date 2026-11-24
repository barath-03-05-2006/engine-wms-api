package com.enginewms.service;

import com.enginewms.config.ApiException;
import com.enginewms.dto.Dtos.*;
import com.enginewms.model.Engine;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Receives edge-device events (IR sensor + barcode camera + UWB position) and runs the
 * pickup -> drop-off -> database flow from the architecture diagram.
 */
@Service
@RequiredArgsConstructor
public class TrackingService {
    private final WarehouseService warehouse;

    private static final class DeviceState {
        boolean loaded;
        String serial;
    }

    private final Map<String, DeviceState> devices = new ConcurrentHashMap<>();

    public TrackingResult handle(TrackingEvent ev, String operator) {
        DeviceState st = devices.computeIfAbsent(ev.deviceId(), k -> new DeviceState());
        synchronized (st) {
            if (ev.irPresent() && !st.loaded) {
                if (ev.barcode() == null || ev.barcode().isBlank()) {
                    return new TrackingResult("WAITING_BARCODE", "Engine detected on forks, waiting for barcode scan", null, null);
                }
                Engine e = warehouse.pickup(ev.barcode(), operator, ev.x(), ev.y());
                st.loaded = true;
                st.serial = e.getSerialNo();
                return new TrackingResult("PICKED_UP", "Engine " + e.getSerialNo() + " picked up", e.getSerialNo(), null);
            }
            if (ev.irPresent()) {
                return new TrackingResult("IDLE", "Engine still on forks, moving to slot", st.serial, null);
            }
            if (!st.loaded) {
                return new TrackingResult("IDLE", "No engine on forks", null, null);
            }
            if (ev.x() == null || ev.y() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "UWB position (x, y) is required to record the drop");
            }
            String slot = warehouse.slotForPosition(ev.x(), ev.y());
            Engine e = warehouse.place(st.serial, null, slot, operator, ev.x(), ev.y(), com.enginewms.model.EventType.DROP);
            st.loaded = false;
            st.serial = null;
            return new TrackingResult("DROPPED", "Engine " + e.getSerialNo() + " stored in " + WarehouseService.location(slot),
                    e.getSerialNo(), slot);
        }
    }
}
