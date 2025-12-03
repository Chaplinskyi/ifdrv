package ua.ifdrive.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.locationtech.jts.geom.Polygon; // ! Важливо: JTS Geometry

import java.time.LocalDateTime;

@Entity
@Table(name = "parking_zones")
@Data
public class ParkingZone {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "osm_id", unique = true)
    private Long osmId;

    private String name;

    // Мапимо PostGIS Geometry в Java об'єкт
    @Column(columnDefinition = "geometry(Polygon, 4326)")
    private Polygon geometry;

    @Column(name = "zone_type")
    private String zoneType = "FREE";

    @Column(name = "price_per_hour")
    private Double pricePerHour = 0.0;

    private Integer capacity;

    private String status = "UNKNOWN";

    @Column(name = "last_status_update")
    private LocalDateTime lastStatusUpdate = LocalDateTime.now();

    @Column(name = "is_active")
    private boolean isActive = true;
}