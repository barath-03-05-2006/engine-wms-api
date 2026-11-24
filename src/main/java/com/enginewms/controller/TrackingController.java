package com.enginewms.controller;

import com.enginewms.config.ApiException;
import com.enginewms.dto.Dtos.*;
import com.enginewms.service.TrackingService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tracking")
public class TrackingController {
    private final TrackingService tracking;
    private final String deviceKey;

    public TrackingController(TrackingService tracking, @Value("${wms.device-key}") String deviceKey) {
        this.tracking = tracking;
        this.deviceKey = deviceKey;
    }

    /**
     * Edge devices call this with the X-Device-Key header. The dashboard simulator calls it with a
     * supervisor/admin token.
     */
    @PostMapping("/event")
    public TrackingResult event(@Valid @RequestBody TrackingEvent ev,
                                @RequestHeader(value = "X-Device-Key", required = false) String key,
                                Authentication auth) {
        boolean deviceOk = key != null && key.equals(deviceKey);
        boolean userOk = auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && auth.getAuthorities().stream().anyMatch(a ->
                a.getAuthority().equals("ROLE_SUPERVISOR") || a.getAuthority().equals("ROLE_ADMIN"));
        if (!deviceOk && !userOk) throw new ApiException(HttpStatus.UNAUTHORIZED, "Device key or supervisor login required");
        String operator = deviceOk ? ev.deviceId() : auth.getName();
        return tracking.handle(ev, operator);
    }
}
