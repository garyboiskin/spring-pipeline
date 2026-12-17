package com.example.springpipeline.controller;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.springpipeline.dto.CustomerDto;
import com.example.springpipeline.service.SpringPipelineService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/requests")
@Tag(name = "Requests", description = "CRUD-like API for request/customer payload handling")
public class RequestController {

    private static final Logger log = LoggerFactory.getLogger(RequestController.class);

    private static final String CUSTOMER_EXAMPLE = """
            {"customerId":1,"firstName":"Alice","lastName":"Smith","email":"alice@example.com","createdAt":null}
            """;
    private static final String PATCHED_CUSTOMER_EXAMPLE = """
            {"customerId":1,"firstName":"Alice","lastName":"Smith","email":"alice.smith@example.com","createdAt":null}
            """;
    private static final String NOT_FOUND_EXAMPLE = """
            {"timestamp":"2026-01-01T00:00:00Z","status":404,"error":"Not Found",\
            "message":"Customer not found: 1","path":"/api/requests/1"}
            """;

    private final SpringPipelineService springPipelineService;

    public RequestController(SpringPipelineService springPipelineService) {
        this.springPipelineService = springPipelineService;
    }

    @Operation(summary = "Get all records", description = "Returns all stored customer/request records.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Records returned",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = CustomerListResponse.class),
                            examples = @ExampleObject(value = "{\"method\":\"GET\",\"body\":{\"customers\":[" + CUSTOMER_EXAMPLE + "]}}"))),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content)
    })
    @GetMapping
    public Map<String, Object> get() {
        log.info("Received GET request on /api/requests");
        return response("GET", springPipelineService.getAll());
    }

    @Operation(summary = "Create record", description = "Creates a new record from the request body.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Record created",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = CustomerResponse.class),
                            examples = @ExampleObject(value = "{\"method\":\"POST\",\"body\":{\"customer\":" + CUSTOMER_EXAMPLE + "}}"))),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content)
    })
    @PostMapping
    public Map<String, Object> post(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Customer to create", required = true,
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = CustomerDto.class),
                            examples = @ExampleObject(value = """
                                    {"firstName":"Alice","lastName":"Smith","email":"alice@example.com"}
                                    """)))
            @RequestBody CustomerDto dto) {
        log.info("Received POST request on /api/requests with body={}", dto);
        return response("POST", springPipelineService.post(dto));
    }

    @Operation(summary = "Replace record", description = "Replaces the record identified by the path customerId. "
            + "A customerId in the body is ignored; an omitted createdAt retains its existing value.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Record replaced",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = CustomerResponse.class),
                            examples = @ExampleObject(value = "{\"method\":\"PUT\",\"body\":{\"customer\":" + CUSTOMER_EXAMPLE + "}}"))),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "404", description = "Customer not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(value = NOT_FOUND_EXAMPLE)))
    })
    @PutMapping("/{customerId}")
    public Map<String, Object> put(
            @Parameter(description = "ID of the customer to replace", example = "1", required = true)
            @PathVariable Long customerId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Replacement customer data", required = true,
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = CustomerDto.class),
                            examples = @ExampleObject(value = """
                                    {"firstName":"Alice","lastName":"Smith","email":"alice@example.com"}
                                    """)))
            @RequestBody CustomerDto body) {
        log.info("Received PUT request on /api/requests/{} with body={}", customerId, body);
        return response("PUT", springPipelineService.put(customerId, body));
    }

    @Operation(summary = "Patch record", description = "Updates the non-null fields of the record identified by the path "
            + "customerId. A customerId in the body is ignored.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Record patched",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = CustomerResponse.class),
                            examples = @ExampleObject(value = "{\"method\":\"PATCH\",\"body\":{\"customer\":" + PATCHED_CUSTOMER_EXAMPLE + "}}"))),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content),
            @ApiResponse(responseCode = "404", description = "Customer not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(value = NOT_FOUND_EXAMPLE)))
    })
    @PatchMapping("/{customerId}")
    public Map<String, Object> patch(
            @Parameter(description = "ID of the customer to update", example = "1", required = true)
            @PathVariable Long customerId,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "Customer fields to update", required = true,
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = CustomerDto.class),
                            examples = @ExampleObject(value = """
                                    {"email":"alice.smith@example.com"}
                                    """)))
            @RequestBody CustomerDto body) {
        log.info("Received PATCH request on /api/requests/{} with body={}", customerId, body);
        return response("PATCH", springPipelineService.patch(customerId, body));
    }

    @Operation(summary = "Delete record", description = "Deletes a record by id using service-side delete behavior.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Record deleted",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = CustomerDeleteResponse.class),
                            examples = @ExampleObject(value = "{\"method\":\"DELETE\",\"body\":{\"customerId\":1}}"))),
            @ApiResponse(responseCode = "401", description = "Unauthorized", content = @Content)
    })
    @DeleteMapping("/{customerId}")
    public Map<String, Object> delete(
            @Parameter(description = "ID of the customer to delete", example = "1", required = true)
            @PathVariable Long customerId) {
        log.info("Received DELETE request on /api/requests/{}", customerId);
        return response("DELETE", springPipelineService.delete(customerId));
    }

    private Map<String, Object> response(String method, Map<String, Object> body) {
        Map<String, Object> response = Map.of("method", method, "body", body == null ? Map.of() : body);
        log.info("Responding to {} request with body={}", method, response);
        return response;
    }

    @Schema(description = "Response containing a list of customers")
    public record CustomerListResponse(String method, CustomerListBody body) {}

    public record CustomerListBody(java.util.List<CustomerDto> customers) {}

    @Schema(description = "Response containing a customer")
    public record CustomerResponse(String method, CustomerBody body) {}

    public record CustomerBody(CustomerDto customer) {}

    @Schema(description = "Response containing the deleted customer ID")
    public record CustomerDeleteResponse(String method, CustomerDeleteBody body) {}

    public record CustomerDeleteBody(Long customerId) {}

    @Schema(description = "Error response returned by the application")
    public record ErrorResponse(String timestamp, int status, String error, String message, String path) {}
}
