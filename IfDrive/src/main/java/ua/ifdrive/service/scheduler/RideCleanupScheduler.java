package ua.ifdrive.service.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ua.ifdrive.entity.Ride;
import ua.ifdrive.repository.RideRepository;
import ua.ifdrive.service.logic.SmartParser;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class RideCleanupScheduler {

    private final RideRepository rideRepository;
    private final SmartParser smartParser;

    // Запускається кожні 10 хвилин (600000 мс)
    @Scheduled(fixedRate = 600000)
    public void cleanupOldRides() {
        log.info("🧹 Починаю очистку старих заявок...");

        // 1. Беремо всі активні
        List<Ride> activeRides = rideRepository.findAllByIsActiveTrueOrderByIdDesc();
        int closedCount = 0;

        for (Ride ride : activeRides) {
            // 2. Перетворюємо текст "Сьогодні 18:00" у реальний час
            LocalDateTime departureTime = smartParser.parseStoredString(ride.getDepartureTime());

            // 3. Додаємо буфер 30 хв (щоб заявка не зникала миттєво)
            LocalDateTime expirationTime = departureTime.plusMinutes(30);

            // 4. Якщо час минув -> закриваємо
            if (LocalDateTime.now().isAfter(expirationTime)) {
                ride.setActive(false);
                rideRepository.save(ride);
                closedCount++;
            }
        }

        if (closedCount > 0) {
            log.info("✅ Автоматично закрито {} застарілих поїздок.", closedCount);
        }
    }
}