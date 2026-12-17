package com.example.springpipeline;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RequestOpenApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void documentsRequestInputsAndResponseShapes() throws Exception {
        JsonNode spec = objectMapper.readTree(mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode paths = spec.path("paths");
        JsonNode collection = paths.path("/api/requests");
        JsonNode item = paths.path("/api/requests/{customerId}");
        JsonNode schemas = spec.path("components").path("schemas");

        for (var entry : Map.of(
                "get", collection.path("get"),
                "post", collection.path("post"),
                "put", item.path("put"),
                "patch", item.path("patch"),
                "delete", item.path("delete")).entrySet()) {
            String method = entry.getKey();
            JsonNode operation = entry.getValue();
            JsonNode content = operation.path("responses").path("200").path("content").path("application/json");
            String schemaName = switch (method) {
                case "get" -> "CustomerListResponse";
                case "delete" -> "CustomerDeleteResponse";
                default -> "CustomerResponse";
            };
            assertEquals("#/components/schemas/" + schemaName, content.path("schema").path("$ref").asText());
            JsonNode example = example(content);
            assertEquals(method.toUpperCase(), example.path("method").asText());
            String bodyField = switch (method) {
                case "get" -> "customers";
                case "delete" -> "customerId";
                default -> "customer";
            };
            assertTrue(example.path("body").has(bodyField), method);
            assertTrue(schemas.path(schemaName).path("properties").has("method"), method);
            assertTrue(schemas.path(schemaName).path("properties").has("body"), method);
            if (!method.equals("get") && !method.equals("post")) {
                JsonNode parameter = operation.path("parameters").get(0);
                assertEquals("customerId", parameter.path("name").asText());
                assertEquals("path", parameter.path("in").asText());
                assertTrue(parameter.path("required").asBoolean());
            }
        }

        assertTrue(schemas.path("CustomerListBody").path("properties").has("customers"));
        assertTrue(schemas.path("CustomerBody").path("properties").has("customer"));
        assertTrue(schemas.path("CustomerDeleteBody").path("properties").has("customerId"));
        for (JsonNode operation : new JsonNode[] {collection.path("post"), item.path("put"), item.path("patch")}) {
            JsonNode request = operation.path("requestBody");
            JsonNode content = request.path("content").path("application/json");
            assertTrue(request.path("required").asBoolean());
            assertEquals("#/components/schemas/CustomerDto", content.path("schema").path("$ref").asText());
            assertFalse(example(content).isMissingNode());
        }
        assertTrue(example(item.path("patch").path("requestBody").path("content").path("application/json")).has("email"));
        for (String method : new String[] {"put", "patch"}) {
            assertEquals("#/components/schemas/ErrorResponse",
                    item.path(method).path("responses").path("404").path("content").path("application/json")
                            .path("schema").path("$ref").asText());
        }
    }

    @Test
    @Transactional
    void documentedExamplesMatchActualRequestsAndResponses() throws Exception {
        JsonNode spec = read(mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        JsonNode collection = spec.path("paths").path("/api/requests");
        JsonNode item = spec.path("paths").path("/api/requests/{customerId}");
        JsonNode tokenResponse = read(mockMvc.perform(post("/api/auth/token")
                        .contentType("application/json")
                        .content("{\"username\":\"admin\",\"password\":\"changeit\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String token = tokenResponse.path("token").asText();

        JsonNode created = perform(post("/api/requests"), token, requestExample(collection.path("post")));
        JsonNode customerId = created.path("body").path("customer").path("customerId");
        assertTrue(customerId.asLong() > 0);
        assertCustomerResponse(collection.path("post"), created, customerId);

        JsonNode listed = perform(get("/api/requests"), token, null);
        JsonNode expectedCustomer = responseExample(collection.path("get")).path("body").path("customers").get(0);
        ObjectNode expectedListedCustomer = expectedCustomer.deepCopy();
        expectedListedCustomer.set("customerId", customerId);
        boolean found = false;
        for (JsonNode customer : listed.path("body").path("customers")) {
            if (customer.path("customerId").equals(customerId)) {
                assertEquals(expectedListedCustomer, customer);
                found = true;
            }
        }
        assertEquals("GET", listed.path("method").asText());
        assertTrue(found);

        String path = "/api/requests/" + customerId;
        assertCustomerResponse(item.path("put"), perform(put(path), token, requestExample(item.path("put"))), customerId);
        assertCustomerResponse(item.path("patch"), perform(patch(path), token, requestExample(item.path("patch"))), customerId);

        ObjectNode expectedDelete = responseExample(item.path("delete")).deepCopy();
        ((ObjectNode) expectedDelete.path("body")).set("customerId", customerId);
        assertEquals(expectedDelete, perform(delete(path), token, null));
    }

    private JsonNode perform(MockHttpServletRequestBuilder request, String token, JsonNode body) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (body != null) {
            request.contentType("application/json").content(objectMapper.writeValueAsString(body));
        }
        return read(mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private void assertCustomerResponse(JsonNode operation, JsonNode actual, JsonNode customerId) {
        ObjectNode expected = responseExample(operation).deepCopy();
        ((ObjectNode) expected.path("body").path("customer")).set("customerId", customerId);
        assertEquals(expected, actual);
    }

    private JsonNode requestExample(JsonNode operation) {
        return example(operation.path("requestBody").path("content").path("application/json"));
    }

    private JsonNode responseExample(JsonNode operation) {
        return example(operation.path("responses").path("200").path("content").path("application/json"));
    }

    private JsonNode read(String json) throws Exception {
        return objectMapper.readTree(json);
    }

    private JsonNode example(JsonNode content) {
        if (content.has("example")) {
            return content.path("example");
        }
        var examples = content.path("examples").elements();
        return examples.hasNext() ? examples.next().path("value") : objectMapper.missingNode();
    }
}
