package com.example.courier.manager;

import com.example.courier.common.NotFoundException;
import com.example.courier.common.PageResponse;
import com.example.courier.office.Office;
import com.example.courier.office.OfficeRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ManagerService {

    private final ManagerRepository repository;
    private final OfficeRepository offices;

    public ManagerService(ManagerRepository repository, OfficeRepository offices) {
        this.repository = repository;
        this.offices = offices;
    }

    public ManagerResponse create(ManagerRequest request) {
        if (repository.existsByEmail(request.email())) {
            throw new IllegalStateException("A manager with this email already exists");
        }
        Manager saved = repository.save(new Manager(request.name(), request.email(), office(request.officeId())));
        return ManagerResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public ManagerResponse get(Long id) {
        return ManagerResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<ManagerResponse> list(Pageable pageable) {
        return PageResponse.of(repository.findAll(pageable), ManagerResponse::from);
    }

    public ManagerResponse update(Long id, ManagerRequest request) {
        Manager manager = find(id);
        if (repository.existsByEmailAndIdNot(request.email(), id)) {
            throw new IllegalStateException("A manager with this email already exists");
        }
        manager.update(request.name(), request.email(), office(request.officeId()));
        return ManagerResponse.from(manager);
    }

    public void delete(Long id) {
        repository.delete(find(id));
        repository.flush();
    }

    private Manager find(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Manager", id));
    }

    private Office office(Long id) {
        return offices.findById(id).orElseThrow(() -> new NotFoundException("Office", id));
    }
}
