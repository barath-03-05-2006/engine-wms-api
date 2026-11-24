package com.enginewms.controller;

import com.enginewms.dto.Dtos.*;
import com.enginewms.service.DeliveryService;
import com.enginewms.service.WarehouseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/delivery")
@RequiredArgsConstructor
public class DeliveryController {
    private final DeliveryService delivery;
    private final WarehouseService warehouse;

    private boolean isSupervisor(Authentication auth) {
        return auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SUPERVISOR") || a.getAuthority().equals("ROLE_ADMIN"));
    }

    /** Supervisors see the whole queue; fork lifters only see engines the supervisor has confirmed. */
    @GetMapping("/today")
    public List<DeliveryView> today(Authentication auth) {
        List<DeliveryView> all = delivery.today();
        if (isSupervisor(auth)) return all;
        return all.stream().filter(v -> v.status().equals("MARKED") || v.status().equals("DISPATCHED")).toList();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPERVISOR','ADMIN')")
    public List<DeliveryView> add(@Valid @RequestBody AddDeliveryRequest req, Authentication auth) {
        delivery.add(req.serialNo(), req.zone(), req.priority(), auth.getName());
        return delivery.today();
    }

    @PostMapping("/upload")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ADMIN')")
    public UploadResult upload(@RequestParam("file") MultipartFile file, Authentication auth) {
        return delivery.upload(file, auth.getName());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ADMIN')")
    public List<DeliveryView> remove(@PathVariable Long id) {
        delivery.remove(id);
        return delivery.today();
    }

    @PostMapping("/confirm")
    @PreAuthorize("hasAnyRole('SUPERVISOR','ADMIN')")
    public ConfirmResult confirm(Authentication auth) { return delivery.confirm(auth.getName()); }

    @GetMapping("/{serial}/plan")
    public RetrievalPlan plan(@PathVariable String serial) { return warehouse.plan(serial); }

    @PostMapping("/{serial}/dispatch")
    public DispatchResult dispatch(@PathVariable String serial, Authentication auth) {
        return delivery.dispatch(serial, auth.getName(), isSupervisor(auth));
    }
}
