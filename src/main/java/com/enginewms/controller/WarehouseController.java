package com.enginewms.controller;

import com.enginewms.dto.Dtos.*;
import com.enginewms.model.Engine;
import com.enginewms.service.WarehouseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class WarehouseController {
    private final WarehouseService warehouse;

    @GetMapping("/grid")
    public GridView grid() { return warehouse.grid(); }

    @GetMapping("/engines")
    public List<EngineView> engines(@RequestParam(defaultValue = "") String q) { return warehouse.searchEngines(q); }

    @GetMapping("/engines/{serial}")
    public EngineView engine(@PathVariable String serial) { return warehouse.engine(serial); }

    @GetMapping("/logs")
    public List<LogView> logs(@RequestParam(defaultValue = "100") int limit) { return warehouse.logs(limit); }

    @GetMapping("/placement/suggest")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ADMIN')")
    public SuggestionView suggest() { return warehouse.suggest(); }

    @PostMapping("/placement")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ADMIN')")
    public EngineView place(@Valid @RequestBody PlacementRequest req, Authentication auth) {
        Engine e = warehouse.place(req.serialNo(), req.partNo(), req.slotCode(), auth.getName(), null, null, null);
        return warehouse.view(e);
    }
}
