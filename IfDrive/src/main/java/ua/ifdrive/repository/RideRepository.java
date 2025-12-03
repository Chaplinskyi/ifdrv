package ua.ifdrive.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.ifdrive.entity.Ride;
import ua.ifdrive.entity.enums.RideType;

import java.util.List;

public interface RideRepository extends JpaRepository<Ride, Long> {
    // Знайти всі активні (для пошуку), новіші зверху
    List<Ride> findAllByIsActiveTrueOrderByIdDesc();

    // Знайти мої активні (для меню "Мої заявки")
    List<Ride> findAllByUserIdAndIsActiveTrue(Long userId);


    @Query("SELECT r FROM Ride r WHERE r.isActive = true AND r.type = :type " +
            "AND (LOWER(r.routeFrom) LIKE LOWER(CONCAT('%', :city, '%')) " +
            "OR LOWER(r.routeTo) LIKE LOWER(CONCAT('%', :city, '%'))) " +
            "ORDER BY r.id DESC")
    List<Ride> searchByCity(@Param("type") RideType type, @Param("city") String city);
}