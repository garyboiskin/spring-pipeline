package com.example.springpipeline;

import com.example.springpipeline.entities.Customer;
import com.example.springpipeline.repository.CustomerRepository;
import com.example.springpipeline.service.SpringPipelineService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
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

        Iterable<Customer> customers = (Iterable<Customer>) result.get("customers");
        List<Customer> customerList = new ArrayList<>();
        customers.forEach(customerList::add);

        assertEquals(2, customerList.size());
        assertEquals("Alice", customerList.get(0).getFirstName());
        assertEquals("Bob", customerList.get(1).getFirstName());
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

        Customer resultCustomer = (Customer) result.get("customer");
        assertEquals("Alice", resultCustomer.getFirstName());
    }
}
