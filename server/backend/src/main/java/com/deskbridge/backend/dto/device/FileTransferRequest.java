package com.deskbridge.backend.dto.device;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class FileTransferRequest {

    @NotBlank
    @Size(max = 255)
    private String fileName;

    @Size(max = 120)
    private String contentType = "application/octet-stream";

    @Min(1)
    @Max(104857600)
    private long sizeBytes;

    @NotBlank
    @Pattern(regexp = "UPLOAD|DOWNLOAD")
    private String direction;

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public String getDirection() {
        return direction;
    }

    public void setDirection(String direction) {
        this.direction = direction;
    }
}
