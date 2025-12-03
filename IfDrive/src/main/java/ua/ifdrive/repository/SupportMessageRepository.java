package ua.ifdrive.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ua.ifdrive.entity.SupportMessage;

public interface SupportMessageRepository extends JpaRepository<SupportMessage, Long> {
    // Тут поки пусто, стандартних методів вистачить
}