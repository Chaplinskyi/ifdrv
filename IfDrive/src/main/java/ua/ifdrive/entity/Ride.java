package ua.ifdrive.entity;

import jakarta.persistence.*;
import lombok.Data;
import ua.ifdrive.entity.enums.RideType;
import java.time.LocalDateTime;

@Entity
@Table(name = "rides")
@Data
public class Ride {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    private RideType type;

    @Column(name = "route_from")
    private String routeFrom;

    @Column(name = "route_to")
    private String routeTo;

    @Column(name = "departure_time")
    private String departureTime;

    private String comment; // Наприклад: "3 місця, 50 грн"

    @Column(name = "is_active")
    private boolean isActive = true;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();
}