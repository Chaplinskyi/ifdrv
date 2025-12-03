package ua.ifdrive.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.ifdrive.entity.TrafficMarker;
import org.locationtech.jts.geom.Point;
import java.util.List;

public interface TrafficMarkerRepository extends JpaRepository<TrafficMarker, Long> {

    // Знайти всі активні маркери в радіусі N метрів
    // ST_DWithin - це супер-швидка функція PostGIS
    @Query(value = """
        SELECT * FROM traffic_markers 
        WHERE is_active = true 
        AND ST_DWithin(location, :userLocation, :distanceInDegrees)
        """, nativeQuery = true)
    List<TrafficMarker> findNearbyMarkers(
            @Param("userLocation") Point userLocation,
            @Param("distanceInDegrees") double distance
    );

    // Примітка: distanceInDegrees для 4326 проекції це трохи складно.
    // Часто краще кастити в geography:
    // WHERE ST_DWithin(location::geography, :userLocation::geography, :meters)
}