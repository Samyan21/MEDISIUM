package MEDISIUM;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class DepartmentController {

    private final DepartmentRepository departmentRepository;
    private final DoctorRepository doctorRepository;

    public DepartmentController(DepartmentRepository departmentRepository, DoctorRepository doctorRepository) {
        this.departmentRepository = departmentRepository;
        this.doctorRepository = doctorRepository;
    }

    @GetMapping("/departments")
    public String departments(@RequestParam(required = false) Long edit,
            @RequestParam(required = false) String error, Model model) {
        model.addAttribute("departments", departmentRepository.findAll());
        if ("linked".equals(error)) {
            model.addAttribute("errorMessage", "This department still has doctors assigned and cannot be deleted.");
        }
        Department department = edit == null
                ? new Department()
                : departmentRepository.findById(edit).orElseGet(Department::new);
        model.addAttribute("department", department);

        return "departments";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST', 'HOSPITAL')")
    @PostMapping("/departments/add")
    public String addDepartment(@ModelAttribute Department department) {
        departmentRepository.save(department);

        return "redirect:/departments";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST', 'HOSPITAL')")
    @PostMapping("/departments/update/{id}")
    public String updateDepartment(@PathVariable Long id, @ModelAttribute Department department) {
        if (departmentRepository.existsById(id)) {
            department.setId(id);
            departmentRepository.save(department);
        }
        return "redirect:/departments";
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPTIONIST', 'HOSPITAL')")
    @PostMapping("/departments/delete/{id}")
    public String deleteDepartment(@PathVariable Long id) {
        Department department = departmentRepository.findById(id).orElse(null);
        if (department == null) {
            return "redirect:/departments";
        }
        if (!doctorRepository.findByDepartmentIgnoreCase(department.getName()).isEmpty()) {
            return "redirect:/departments?error=linked";
        }
        departmentRepository.deleteById(id);
        return "redirect:/departments";
    }
}
