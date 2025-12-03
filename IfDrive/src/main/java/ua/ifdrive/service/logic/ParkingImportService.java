package ua.ifdrive.service.logic;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import ua.ifdrive.entity.ParkingZone;
import ua.ifdrive.repository.ParkingZoneRepository;

import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class ParkingImportService {

    private final ParkingZoneRepository parkingRepository;
    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), 4326);
    private final RestTemplate restTemplate = new RestTemplate(); // Для HTTP запитів

    // URL Overpass API (публічний безкоштовний сервер)
    private static final String OVERPASS_URL = "https://overpass-api.de/api/interpreter";

    public String importParkingFromOSM() {
        log.info("🌍 Починаю імпорт парковок з OpenStreetMap...");

        // 1. Формуємо запит (Query Language Overpass)
        // Шукаємо у bounding box Франківська (або по імені area)
        // area["name"="Івано-Франківськ"]->.searchArea;
        // way["amenity"="parking"](area.searchArea);
        String query = """
                [out:json][timeout:180];
                (
                  way["amenity"="parking"](48.88,24.65,48.96,24.76);
                );
                out geom;
                """;

        try {
            // 2. Відправляємо запит
            String response = restTemplate.postForObject(OVERPASS_URL, "data=" + query, String.class);

            // 3. Парсимо JSON
            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(response);
            JsonNode elements = root.path("elements");

            int count = 0;
            int updated = 0;

            for (JsonNode node : elements) {
                // Нам цікаві тільки 'way' (це контури/полігони)
                if (!node.path("type").asText().equals("way")) continue;

                Long osmId = node.path("id").asLong();
                JsonNode tags = node.path("tags");
                JsonNode geometryNode = node.path("geometry");

                // 4. Створюємо геометрію (Полігон)
                Polygon polygon = buildPolygon(geometryNode);
                if (polygon == null) continue; // Не вдалося побудувати

                // 5. Зберігаємо в БД
                ParkingZone zone = parkingRepository.findByOsmId(osmId)
                        .orElse(new ParkingZone());

                zone.setOsmId(osmId);
                zone.setGeometry(polygon);

                // Пробуємо витягнути назву або тип
                if (tags.has("name")) zone.setName(tags.get("name").asText());
                else zone.setName("Парковка #" + osmId);

                // Якщо в OSM написано fee=yes -> ставимо синю зону (умовно)
                if (tags.has("fee") && tags.get("fee").asText().equals("yes")) {
                    zone.setZoneType("PAID_Z1");
                }

                if (tags.has("capacity")) {
                    try {
                        zone.setCapacity(Integer.parseInt(tags.get("capacity").asText()));
                    } catch (NumberFormatException ignored) {}
                }

                parkingRepository.save(zone);

                if (zone.getId() != null) updated++; else count++;
            }

            return "✅ Імпорт завершено! Оброблено об'єктів: " + elements.size() + ". (Нових/Оновлених: " + (count + updated) + ")";

        } catch (Exception e) {
            log.error("Помилка імпорту OSM", e);
            return "❌ Помилка імпорту: " + e.getMessage();
        }
    }

    // Допоміжний метод: перетворює JSON точки в JTS Polygon
    private Polygon buildPolygon(JsonNode geometryNode) {
        if (geometryNode == null || !geometryNode.isArray()) return null;

        List<Coordinate> coords = new ArrayList<>();
        for (JsonNode point : geometryNode) {
            double lat = point.get("lat").asDouble();
            double lon = point.get("lon").asDouble();
            coords.add(new Coordinate(lon, lat)); // PostGIS любить порядок (Lon, Lat)
        }

        // Полігон має бути замкненим (перша точка = остання)
        if (!coords.isEmpty() && !coords.get(0).equals(coords.get(coords.size() - 1))) {
            coords.add(coords.get(0));
        }

        if (coords.size() < 4) return null; // Полігон це мінімум 3 точки + 1 замикаюча

        return geometryFactory.createPolygon(coords.toArray(new Coordinate[0]));
    }
}