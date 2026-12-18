package com.example.courier.customer;

import com.example.courier.common.NotFoundException;
import com.example.courier.common.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CustomerService {

    private final CustomerRepository repository;

    public CustomerService(CustomerRepository repository) {
        this.repository = repository;
    }

    public CustomerResponse create(CustomerRequest request) {
        if (repository.existsByEmail(request.email())) {
            throw new IllegalStateException("A customer with this email already exists");
        }
        Customer saved = repository.save(new Customer(request.name(), request.email(), request.phoneNumber()));
        return CustomerResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(Long id) {
        return CustomerResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> list(Pageable pageable) {
        return PageResponse.of(repository.findAll(pageable), CustomerResponse::from);
    }

    public CustomerResponse update(Long id, CustomerRequest request) {
        Customer customer = find(id);
        if (repository.existsByEmailAndIdNot(request.email(), id)) {
            throw new IllegalStateException("A customer with this email already exists");
        }
        customer.update(request.name(), request.email(), request.phoneNumber());
        return CustomerResponse.from(customer);
    }

    public void delete(Long id) {
        repository.delete(find(id));
        repository.flush();
    }

    private Customer find(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Customer", id));
    }
}
