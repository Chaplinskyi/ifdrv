package ua.ifdrive.dto;

import lombok.Data;
import java.util.List;

@Data
public class ParkingDTO {
    private Long id;
    private String name;
    private String zoneType;
    private Double pricePerHour;
    private String status;

    // Список точок полігону: [[lat, lng], [lat, lng], ...]
    private List<List<Double>> coordinates;
}