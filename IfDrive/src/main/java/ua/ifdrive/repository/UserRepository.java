package ua.ifdrive.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import ua.ifdrive.entity.User;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    // Поки що нам вистачить стандартних методів (findById, save)
    // Spring Data реалізує їх автоматично
}