package ua.ifdrive.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.MultiPolygon;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.ifdrive.dto.ParkingDTO;
import ua.ifdrive.entity.ParkingZone;
import ua.ifdrive.repository.ParkingZoneRepository;
import ua.ifdrive.repository.UserRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/parking")
@RequiredArgsConstructor
@Slf4j
public class ParkingController {

    private final ParkingZoneRepository parkingRepository;

    private final UserRepository userRepository;

    @GetMapping
    public ResponseEntity<List<ParkingDTO>> getAllParking() {
        try {
            List<ParkingZone> zones = parkingRepository.findAll();
            List<ParkingDTO> dtos = new ArrayList<>();

            for (ParkingZone zone : zones) {
                Geometry geom = zone.getGeometry();
                if (geom == null || geom.isEmpty()) continue;

                // Перетворюємо геометрію в список точок
                List<List<Double>> coords = extractCoordinates(geom);

                // Якщо вдалося витягнути координати - додаємо в список
                if (!coords.isEmpty()) {
                    ParkingDTO dto = new ParkingDTO();
                    dto.setId(zone.getId());
                    dto.setName(zone.getName());
                    dto.setZoneType(zone.getZoneType());
                    dto.setPricePerHour(zone.getPricePerHour());
                    dto.setStatus(zone.getStatus());
                    dto.setCoordinates(coords);
                    dtos.add(dto);
                }
            }

            log.info("Віддаю {} парковок (DTO)", dtos.size());
            return ResponseEntity.ok(dtos);

        } catch (Exception e) {
            log.error("Помилка API", e);
            return ResponseEntity.ok(List.of());
        }
    }

    // Ручний екстрактор координат (працює залізно)
    private List<List<Double>> extractCoordinates(Geometry geom) {
        List<List<Double>> result = new ArrayList<>();

        // Працюємо тільки з Полігонами (ігноруємо точки і лінії)
        if (geom instanceof Polygon) {
            for (Coordinate c : geom.getCoordinates()) {
                // Leaflet чекає [Lat, Lng], а PostGIS зберігає [Lng, Lat] (або навпаки, залежить від імпорту)
                // У нашому імпортері ми робили (lon, lat). Тому тут міняємо місцями:
                result.add(List.of(c.y, c.x));
            }
        }
        else if (geom instanceof MultiPolygon) {
            // Для мультиполігону беремо тільки перший шматок (спрощення для карти)
            Geometry part = geom.getGeometryN(0);
            for (Coordinate c : part.getCoordinates()) {
                result.add(List.of(c.y, c.x));
            }
        }

        return result;
    }

    // DTO для отримання даних від фронтенду
    @lombok.Data
    static class StatusUpdateRequest {
        private Long parkingId;
        private String status; // FREE, BUSY, FULL
        private Double userLat;
        private Double userLon;
        private Long userId;
    }

    @org.springframework.web.bind.annotation.PostMapping("/status")
    public ResponseEntity<?> updateStatus(@org.springframework.web.bind.annotation.RequestBody StatusUpdateRequest request) {

        // 1. Перевірка геопозиції
        boolean isNear = parkingRepository.isUserNearParking(
                request.getParkingId(), request.getUserLat(), request.getUserLon()
        );

        if (!isNear) {
            return ResponseEntity.badRequest().body("⛔️ Ви занадто далеко! (Потрібно бути в межах 100м)");
        }

        // 2. Оновлення статусу парковки
        return parkingRepository.findById(request.getParkingId())
                .map(zone -> {
                    zone.setStatus(request.getStatus());
                    zone.setLastStatusUpdate(java.time.LocalDateTime.now());
                    parkingRepository.save(zone);

                    // 3. ГЕЙМІФІКАЦІЯ: Нарахування балів юзеру
                    if (request.getUserId() != null) {
                        userRepository.findById(request.getUserId()).ifPresent(user -> {
                            // +2 бали за активність
                            user.setTrustScore(user.getTrustScore() + 2);
                            user.setLastActiveAt(java.time.LocalDateTime.now());
                            userRepository.save(user);
                            log.info("Юзер {} отримав +2 бали. Рейтинг: {}", user.getUsername(), user.getTrustScore());
                        });
                    }

                    return ResponseEntity.ok("✅ Статус оновлено! Вам нараховано +2 бали до рейтингу.");
                })
                .orElse(ResponseEntity.notFound().build());
    }
}