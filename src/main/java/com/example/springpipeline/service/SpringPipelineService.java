package com.example.springpipeline.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.example.springpipeline.dto.CustomerDto;
import com.example.springpipeline.entities.Customer;
import com.example.springpipeline.repository.CustomerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SpringPipelineService {

    private static final Logger log = LoggerFactory.getLogger(SpringPipelineService.class);

    private final CustomerRepository customerRepository;

    public SpringPipelineService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    public Map<String, Object> getAll() {
       log.info("Processing GET All");
       List<CustomerDto> customers = new ArrayList<>();
       customerRepository.findAll().forEach(customer -> customers.add(toDto(customer)));
       return Map.of("customers", customers);
    }

    public Map<String, Object> getById(Long id) {
        log.info("Processing GET by ID: {}", id);
        Customer customer = customerRepository.findById(id).orElse(null);
        CustomerDto dto = customer == null ? null : toDto(customer);
        return Map.of("customer", dto);
    }

    public Map<String, Object> post(CustomerDto dto) {
       log.info("Processing POST request payload={}", dto);

       Customer customer = toEntity(dto);
       Customer savedCustomer = customerRepository.save(customer);
       return Map.of("customer", toDto(savedCustomer));
    }

    public Map<String, Object> put(Long customerId, CustomerDto dto) {
       log.info("Processing PUT request customerId={} payload={}", customerId, dto);
       Customer existing = findExisting(customerId);
       Customer customer = toEntity(dto);
       customer.setCustomerId(customerId);
       if (customer.getCreatedAt() == null) {
          customer.setCreatedAt(existing.getCreatedAt());
       }
       return Map.of("customer", toDto(customerRepository.save(customer)));
    }

    public Map<String, Object> patch(Long customerId, CustomerDto dto) {
       log.info("Processing PATCH request customerId={} payload={}", customerId, dto);
       Customer customer = findExisting(customerId);
       if (dto.getFirstName() != null) {
          customer.setFirstName(dto.getFirstName());
       }
       if (dto.getLastName() != null) {
          customer.setLastName(dto.getLastName());
       }
       if (dto.getEmail() != null) {
          customer.setEmail(dto.getEmail());
       }
       if (dto.getCreatedAt() != null) {
          customer.setCreatedAt(dto.getCreatedAt());
       }
       return Map.of("customer", toDto(customerRepository.save(customer)));
    }

    private Customer findExisting(Long customerId) {
       return customerRepository.findById(customerId)
             .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                   "Customer not found: " + customerId));
    }

    public Map<String, Object> delete(Long customerId) {
       log.info("Processing DELETE request with customerId={}", customerId);
       customerRepository.deleteById(customerId);
       return Map.of("customerId", customerId);
    }

    private CustomerDto toDto(Customer customer) {
       CustomerDto dto = new CustomerDto();
       dto.setCustomerId(customer.getCustomerId());
       dto.setFirstName(customer.getFirstName());
       dto.setLastName(customer.getLastName());
       dto.setEmail(customer.getEmail());
       dto.setCreatedAt(customer.getCreatedAt());
       return dto;
    }

    private Customer toEntity(CustomerDto dto) {
       Customer customer = new Customer();
       customer.setCustomerId(dto.getCustomerId());
       customer.setFirstName(dto.getFirstName());
       customer.setLastName(dto.getLastName());
       customer.setEmail(dto.getEmail());
       customer.setCreatedAt(dto.getCreatedAt());
       return customer;
    }
}
