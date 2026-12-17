package com.example.springpipeline.dto;

import java.sql.Timestamp;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class CustomerDto {
    @Schema(description = "Customer ID; ignored in PUT and PATCH bodies", example = "1")
    private Long customerId;
    @Schema(example = "Alice")
    private String firstName;
    @Schema(example = "Smith")
    private String lastName;
    @Schema(example = "alice@example.com")
    private String email;
    @Schema(description = "Creation timestamp, if provided", example = "2026-01-01T00:00:00.000+00:00")
    private Timestamp createdAt;
}
