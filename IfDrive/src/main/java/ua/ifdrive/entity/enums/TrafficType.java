package ua.ifdrive.entity.enums;

public enum TrafficType {
    POLICE(60),       // 60 хв
    JAM(45),          // 45 хв
    ACCIDENT(90),     // 90 хв
    ROAD_WORK(1440),  // 24 години
    HAZARD(180);      // 3 години

    private final int ttlMinutes;

    TrafficType(int ttlMinutes) {
        this.ttlMinutes = ttlMinutes;
    }

    public int getTtlMinutes() {
        return ttlMinutes;
    }
}