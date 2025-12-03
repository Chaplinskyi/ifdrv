package ua.ifdrive.entity;

import jakarta.persistence.*;
import lombok.Data;
import ua.ifdrive.entity.enums.UserAchievement;
import ua.ifdrive.entity.enums.UserRole;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "users")
@Data
public class User {

    @Id
    @Column(name = "chat_id")
    private Long chatId;

    @Column(name = "username")
    private String username;

    @Column(name = "phone_number")
    private String phoneNumber;

    @Column(name = "car_number")
    private String carNumber;

    @Column(name = "trust_score")
    private Integer trustScore = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "role") // Переконайся, що в БД це вже VARCHAR (ми це виправляли раніше)
    private UserRole role = UserRole.USER;

    @Column(name = "created_at")
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "last_active_at")
    private LocalDateTime lastActiveAt = LocalDateTime.now();

    @Column(name = "last_support_request_at")
    private LocalDateTime lastSupportRequestAt;

    // --- НОВЕ ПОЛЕ: Список досягнень ---
    // FetchType.EAGER означає, що ми завантажуємо досягнення одразу разом з юзером
    @ElementCollection(targetClass = UserAchievement.class, fetch = FetchType.EAGER)
    @CollectionTable(name = "user_achievements", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "achievement")
    private Set<UserAchievement> achievements = new HashSet<>();
}