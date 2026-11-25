package MEDISIUM;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AmbulanceController {

    private final AmbulanceRequestRepository requests;

    public AmbulanceController(AmbulanceRequestRepository requests) {
        this.requests = requests;
    }

    @GetMapping("/ambulance/request")
    public String request() {
        return "ambulance-request";
    }

    @GetMapping("/ambulances")
    public String dispatcher() {
        return "ambulances";
    }

    @GetMapping("/ambulances/driver/{id}")
    public String driver(@PathVariable Long id, Model model) {
        AmbulanceRequest request = requests.findById(id).orElse(null);
        if (request == null) {
            return "redirect:/ambulances";
        }
        model.addAttribute("requestId", id);
        model.addAttribute("ambulanceCode", request.getAmbulanceCode());
        return "ambulance-driver";
    }

    @GetMapping("/ambulance/track/{token}")
    public String track(@PathVariable String token, Model model) {
        model.addAttribute("trackingToken", token);
        return "ambulance-tracking";
    }

    @GetMapping("/ambulance/track")
    public String trackFromPatientPortal(@RequestParam String token) {
        String normalizedToken = token == null ? "" : token.trim();
        if (!normalizedToken.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")) {
            return "redirect:/patient/home?trackingError";
        }
        return "redirect:/ambulance/track/" + normalizedToken;
    }
}
