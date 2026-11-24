package com.enginewms.dto;

import com.enginewms.model.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class Dtos {
    private Dtos() {}

    public record LoginRequest(@NotBlank String username, @NotBlank String password, String role) {}
    public record LoginResponse(String token, String username, String fullName, String role) {}

    public record SlotView(String code, String row, int col, String status, String serialNo, String partNo, boolean justUpdated) {}
    public record GridStats(int total, int occupied, int available, int pending, int target, int deliveredToday, int occupancyPct) {}
    public record Layout(int rows, int cols, double cellWidth, double cellHeight) {}
    public record GridView(List<String> rows, int cols, List<SlotView> slots, GridStats stats, Layout layout) {}

    public record EngineView(String serialNo, String partNo, String status, String slotCode, String location,
                             LocalDateTime storedAt, LocalDateTime dispatchedAt) {}
    public record LogView(Long id, String serialNo, String eventType, String fromSlot, String toSlot,
                          Double posX, Double posY, String operator, String note, LocalDateTime createdAt) {}

    public record DeliveryView(Long id, String serialNo, String partNo, String status, String slotCode, String location,
                               String zone, String priority, LocalDateTime storedAt, String markedBy, int blockers) {}
    public record AddDeliveryRequest(@NotBlank String serialNo, String zone, String priority) {}
    public record UploadResult(int added, int duplicates, int notFound, List<String> notFoundSerials) {}
    public record ConfirmResult(int confirmed) {}

    public record PlacementRequest(@NotBlank String serialNo, String partNo, String slotCode) {}
    public record SuggestionView(String slotCode, String location) {}

    public record BlockerView(String serialNo, String slotCode, String movedTo) {}
    public record RetrievalPlan(String serialNo, String slotCode, String location, List<BlockerView> blockers) {}
    public record DispatchResult(String serialNo, String fromSlot, List<BlockerView> relocations) {}

    public record TrackingEvent(@NotBlank String deviceId, boolean irPresent, String barcode, Double x, Double y) {}
    public record TrackingResult(String state, String message, String serialNo, String slotCode) {}

    public record CreateUserRequest(@NotBlank String username, @NotBlank @Size(min = 6) String password,
                                    String fullName, @NotNull Role role) {}
    public record UserView(Long id, String username, String fullName, String role, boolean active) {}
}
