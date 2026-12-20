package com.deskbridge.backend.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.deskbridge.backend.config.DeskBridgeProperties;
import com.deskbridge.backend.dto.device.FileTransferRequest;
import com.deskbridge.backend.exception.ApiException;
import com.deskbridge.backend.model.FileTransfer;
import com.deskbridge.backend.repository.FileTransferRepository;
import com.deskbridge.backend.security.SecurityUtils;
import com.deskbridge.backend.service.AuditService;
import com.deskbridge.backend.service.DeviceService;
import com.deskbridge.backend.websocket.RealtimeEventPublisher;
import jakarta.validation.Valid;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class FileTransferController {

    private final FileTransferRepository transferRepository;
    private final DeviceService deviceService;
    private final DeskBridgeProperties properties;
    private final AuditService auditService;
    private final RealtimeEventPublisher eventPublisher;

    public FileTransferController(
            FileTransferRepository transferRepository,
            DeviceService deviceService,
            DeskBridgeProperties properties,
            AuditService auditService,
            RealtimeEventPublisher eventPublisher
    ) {
        this.transferRepository = transferRepository;
        this.deviceService = deviceService;
        this.properties = properties;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @PostMapping("/devices/{deviceId}/transfers")
    public ResponseEntity<FileTransfer> create(
            @PathVariable String deviceId,
            @Valid @RequestBody FileTransferRequest request
    ) {
        String userId = SecurityUtils.currentUserId();
        deviceService.requireOwned(userId, deviceId);
        if (request.getSizeBytes() > properties.getFiles().getMaxUploadBytes()) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "File exceeds configured limit");
        }
        String name = request.getFileName().toLowerCase();
        if (name.endsWith(".exe") || name.endsWith(".bat") || name.endsWith(".cmd") || name.endsWith(".ps1")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TYPE_BLOCKED", "Executable transfers are blocked");
        }

        FileTransfer transfer = new FileTransfer();
        transfer.setDeviceId(deviceId);
        transfer.setRequesterUserId(userId);
        transfer.setFileName(request.getFileName());
        transfer.setContentType(request.getContentType());
        transfer.setSizeBytes(request.getSizeBytes());
        transfer.setDirection(request.getDirection());
        transfer.setStatus("AUTHORIZED");
        transfer = transferRepository.save(transfer);

        auditService.record(userId, "FILE_TRANSFER_AUTHORIZED", "file_transfer", transfer.getId(),
                Map.of("fileName", transfer.getFileName(), "direction", transfer.getDirection()));
        eventPublisher.publishToDevice(deviceId, "file.transfer", Map.of(
                "transferId", transfer.getId(),
                "fileName", transfer.getFileName(),
                "direction", transfer.getDirection(),
                "sizeBytes", transfer.getSizeBytes()
        ));
        return ResponseEntity.ok(transfer);
    }

    @GetMapping("/transfers")
    public ResponseEntity<List<FileTransfer>> history() {
        return ResponseEntity.ok(transferRepository.findByRequesterUserIdOrderByCreatedAtDesc(SecurityUtils.currentUserId()));
    }

    @PostMapping(value = "/transfers/{transferId}/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FileTransfer> upload(
            @PathVariable String transferId,
            @RequestPart("file") MultipartFile file
    ) throws IOException {
        FileTransfer transfer = requireOwnedTransfer(transferId);
        if (!"UPLOAD".equals(transfer.getDirection()) || !"AUTHORIZED".equals(transfer.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "TRANSFER_INVALID", "Transfer is not open for upload");
        }
        if (file.getSize() > properties.getFiles().getMaxUploadBytes()) {
            throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "File exceeds configured limit");
        }
        validateExtension(file.getOriginalFilename());

        Path dir = Path.of(properties.getFiles().getTempDir());
        Files.createDirectories(dir);
        Path target = dir.resolve(transfer.getId() + "-" + sanitize(file.getOriginalFilename()));
        file.transferTo(target);

        transfer.setFileName(file.getOriginalFilename());
        transfer.setSizeBytes(file.getSize());
        transfer.setContentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType());
        transfer.setStatus("COMPLETED");
        transfer.setCompletedAt(Instant.now());
        transfer = transferRepository.save(transfer);
        auditService.record(SecurityUtils.currentUserId(), "FILE_UPLOAD_COMPLETED", "file_transfer",
                transfer.getId(), Map.of("bytes", transfer.getSizeBytes()));
        eventPublisher.publishToDevice(transfer.getDeviceId(), "file.uploaded", Map.of(
                "transferId", transfer.getId(),
                "path", target.toAbsolutePath().toString()
        ));
        return ResponseEntity.ok(transfer);
    }

    @GetMapping("/transfers/{transferId}/download")
    public ResponseEntity<Resource> download(@PathVariable String transferId) throws IOException {
        FileTransfer transfer = requireOwnedTransfer(transferId);
        Path dir = Path.of(properties.getFiles().getTempDir());
        Path match = Files.list(dir)
                .filter(path -> path.getFileName().toString().startsWith(transferId + "-"))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "FILE_MISSING", "Transfer file not found"));
        Resource resource = new FileSystemResource(match);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + transfer.getFileName() + "\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(resource);
    }

    private FileTransfer requireOwnedTransfer(String transferId) {
        FileTransfer transfer = transferRepository.findById(transferId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "TRANSFER_NOT_FOUND", "Transfer not found"));
        if (!transfer.getRequesterUserId().equals(SecurityUtils.currentUserId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "TRANSFER_FORBIDDEN", "Not allowed for this transfer");
        }
        return transfer;
    }

    private void validateExtension(String name) {
        if (name == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_NAME_REQUIRED", "Filename required");
        }
        String lower = name.toLowerCase();
        Set<String> blocked = Set.of(".exe", ".bat", ".cmd", ".ps1", ".msi", ".scr", ".com");
        for (String ext : blocked) {
            if (lower.endsWith(ext)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_TYPE_BLOCKED", "Executable transfers are blocked");
            }
        }
    }

    private String sanitize(String name) {
        return name.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
