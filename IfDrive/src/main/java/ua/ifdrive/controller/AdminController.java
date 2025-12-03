package ua.ifdrive.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import ua.ifdrive.entity.ParkingZone;
import ua.ifdrive.repository.ParkingZoneRepository;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ParkingZoneRepository parkingRepository;

    // 1. Головна сторінка - Список парковок
    @GetMapping("/parking")
    public String listParking(Model model) {
        model.addAttribute("zones", parkingRepository.findAll());
        return "admin_parking_list"; // Назва HTML файлу
    }

    // 2. Сторінка редагування однієї парковки
    @GetMapping("/parking/edit/{id}")
    public String editParking(@PathVariable Long id, Model model) {
        ParkingZone zone = parkingRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid parking Id:" + id));
        model.addAttribute("zone", zone);
        return "admin_parking_edit";
    }

    // 3. Збереження змін
    @PostMapping("/parking/update/{id}")
    public String updateParking(@PathVariable Long id, @ModelAttribute ParkingZone zoneForm) {
        ParkingZone existing = parkingRepository.findById(id).get();

        // Оновлюємо тільки те, що дозволено міняти адміну
        existing.setName(zoneForm.getName());
        existing.setPricePerHour(zoneForm.getPricePerHour());
        existing.setZoneType(zoneForm.getZoneType());
        existing.setCapacity(zoneForm.getCapacity());

        parkingRepository.save(existing);
        return "redirect:/admin/parking";
    }
}