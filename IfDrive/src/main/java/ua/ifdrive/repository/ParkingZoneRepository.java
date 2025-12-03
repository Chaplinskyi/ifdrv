package ua.ifdrive.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.ifdrive.entity.ParkingZone;
import java.util.Optional;

public interface ParkingZoneRepository extends JpaRepository<ParkingZone, Long> {

    Optional<ParkingZone> findByOsmId(Long osmId);

    // 🔥 МАГІЯ POSTGIS
    // Перевіряє, чи знаходиться точка (userLat, userLon)
    // в межах 100 метрів від парковки (id)
    // 4326 -> 3857 (проекція для метрів)
    @Query(value = """
        SELECT COUNT(*) > 0 
        FROM parking_zones 
        WHERE id = :parkingId 
        AND ST_DWithin(
            geometry::geography, 
            ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, 
            100 -- Дистанція в метрах (можна змінити на 50 або 200)
        )
    """, nativeQuery = true)
    boolean isUserNearParking(@Param("parkingId") Long parkingId,
                              @Param("lat") Double lat,
                              @Param("lon") Double lon);
}