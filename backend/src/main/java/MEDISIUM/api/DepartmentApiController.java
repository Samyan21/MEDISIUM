package MEDISIUM.api;

import java.net.URI;
import java.util.List;

import MEDISIUM.Department;
import MEDISIUM.DepartmentRepository;
import MEDISIUM.DoctorRepository;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.CONFLICT;

@RestController
@RequestMapping("/api/departments")
public class DepartmentApiController {
    private final DepartmentRepository departments;
    private final DoctorRepository doctors;

    public DepartmentApiController(DepartmentRepository departments, DoctorRepository doctors) {
        this.departments = departments;
        this.doctors = doctors;
    }

    @GetMapping
    public List<Department> list() {
        return departments.findAll();
    }

    @GetMapping("/{id}")
    public Department get(@PathVariable Long id) {
        return departments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Department not found"));
    }

    @PostMapping
    public ResponseEntity<Department> create(@Valid @RequestBody Department department) {
        department.setId(null);
        Department saved = departments.save(department);
        return ResponseEntity.created(URI.create("/api/departments/" + saved.getId())).body(saved);
    }

    @PutMapping("/{id}")
    public Department update(@PathVariable Long id, @Valid @RequestBody Department department) {
        if (!departments.existsById(id)) {
            throw new ResponseStatusException(NOT_FOUND, "Department not found");
        }
        department.setId(id);
        return departments.save(department);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (!departments.existsById(id)) {
            throw new ResponseStatusException(NOT_FOUND, "Department not found");
        }
        Department existing = departments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Department not found"));
        if (!doctors.findByDepartmentIgnoreCase(existing.getName()).isEmpty()) {
            throw new ResponseStatusException(CONFLICT, "Department still has doctors assigned");
        }
        departments.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
