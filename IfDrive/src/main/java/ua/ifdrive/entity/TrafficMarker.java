package ua.ifdrive.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.locationtech.jts.geom.Point; // ! Важливо: саме цей імпорт
import ua.ifdrive.entity.enums.TrafficType;

import java.time.LocalDateTime;

@Entity
@Table(name = "traffic_markers")
@Data
public class TrafficMarker {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Мапінг геометрії PostGIS в Java об'єкт
    @Column(columnDefinition = "geometry(Point,4326)")
    private Point location;

    @Enumerated(EnumType.STRING)
    @Column(name = "type")
    private TrafficType type; // Твій Enum (POLICE, JAM, etc.)

    private String description;

    @Column(name = "reporter_id")
    private Long reporterId;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "is_active")
    private boolean isActive = true;
}