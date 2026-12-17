package com.example.springpipeline;

import com.example.springpipeline.dto.CustomerDto;
import com.example.springpipeline.entities.Customer;
import com.example.springpipeline.repository.CustomerRepository;
import com.example.springpipeline.service.SpringPipelineService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TestSpringPipelineService {
    @Test
    public void testGetAll() {
        CustomerRepository customerRepository = mock(CustomerRepository.class);

        Customer first = new Customer();
        first.setFirstName("Alice");
        first.setLastName("Smith");
        first.setEmail("alice@example.com");

        Customer second = new Customer();
        second.setFirstName("Bob");
        second.setLastName("Jones");
        second.setEmail("bob@example.com");

        when(customerRepository.findAll()).thenReturn(List.of(first, second));

        SpringPipelineService service = new SpringPipelineService(customerRepository);
        Map<String, Object> result = service.getAll();

        List<CustomerDto> customers = (List<CustomerDto>) result.get("customers");

        assertEquals(2, customers.size());
        assertEquals("Alice", customers.get(0).getFirstName());
        assertEquals("Bob", customers.get(1).getFirstName());
    }

    @Test
    public void testGetById() {
        CustomerRepository customerRepository = mock(CustomerRepository.class);
        Customer customer = new Customer();
        customer.setFirstName("Alice");
        customer.setLastName("Smith");
        customer.setEmail("alice@example.com");

        when(customerRepository.findById(1L)).thenReturn(java.util.Optional.of(customer));

        SpringPipelineService service = new SpringPipelineService(customerRepository);
        Map<String, Object> result = service.getById(1L);

        CustomerDto resultCustomer = (CustomerDto) result.get("customer");
        assertEquals("Alice", resultCustomer.getFirstName());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 2L)
    void putUsesPathIdInsteadOfBodyId(Long bodyId) {
        CustomerRepository repository = mock(CustomerRepository.class);
        Customer existing = new Customer();
        existing.setCustomerId(1L);
        existing.setCreatedAt(java.sql.Timestamp.valueOf("2026-01-01 00:00:00"));
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CustomerDto dto = new CustomerDto();
        dto.setCustomerId(bodyId);
        dto.setFirstName("Updated");

        CustomerDto result = (CustomerDto) new SpringPipelineService(repository).put(1L, dto).get("customer");

        assertEquals(1L, result.getCustomerId());
        assertEquals("Updated", result.getFirstName());
        assertEquals(existing.getCreatedAt(), result.getCreatedAt());
        verify(repository).findById(1L);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 2L)
    void patchUsesPathIdInsteadOfBodyId(Long bodyId) {
        CustomerRepository repository = mock(CustomerRepository.class);
        Customer existing = new Customer();
        existing.setCustomerId(1L);
        existing.setLastName("Smith");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));
        CustomerDto dto = new CustomerDto();
        dto.setCustomerId(bodyId);
        dto.setFirstName("Updated");

        CustomerDto result = (CustomerDto) new SpringPipelineService(repository).patch(1L, dto).get("customer");

        assertEquals(1L, result.getCustomerId());
        assertEquals("Updated", result.getFirstName());
        assertEquals("Smith", result.getLastName());
        verify(repository).findById(1L);
    }

    @Test
    void updatesReturnNotFoundForUnknownPathId() {
        CustomerRepository repository = mock(CustomerRepository.class);
        when(repository.findById(1L)).thenReturn(Optional.empty());
        SpringPipelineService service = new SpringPipelineService(repository);
        CustomerDto dto = new CustomerDto();
        dto.setCustomerId(2L);

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.put(1L, dto)).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class, () -> service.patch(1L, dto)).getStatusCode());
        verify(repository, never()).save(any(Customer.class));
    }
}
