package com.example.courier.office;

import com.example.courier.common.NotFoundException;
import com.example.courier.common.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OfficeService {

    private final OfficeRepository repository;

    public OfficeService(OfficeRepository repository) {
        this.repository = repository;
    }

    public OfficeResponse create(OfficeRequest request) {
        return OfficeResponse.from(repository.save(new Office(request.name(), request.location())));
    }

    @Transactional(readOnly = true)
    public OfficeResponse get(Long id) {
        return OfficeResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<OfficeResponse> list(Pageable pageable) {
        return PageResponse.of(repository.findAll(pageable), OfficeResponse::from);
    }

    public OfficeResponse update(Long id, OfficeRequest request) {
        Office office = find(id);
        office.update(request.name(), request.location());
        return OfficeResponse.from(office);
    }

    public void delete(Long id) {
        repository.delete(find(id));
        repository.flush();
    }

    private Office find(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Office", id));
    }
}
