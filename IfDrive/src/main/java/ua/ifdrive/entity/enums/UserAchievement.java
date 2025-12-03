package ua.ifdrive.entity.enums;

import lombok.Getter;

@Getter
public enum UserAchievement {
    FIRST_LOGIN("🆕", "Перший вхід"),
    HELPER("🤝", "Рятівник"),
    WATCHMAN("👀", "Вартовий"),
    PARKING_MASTER("🅿️", "Паркувальник"),
    LEGEND("👑", "Легенда");

    private final String emoji;
    private final String title;

    UserAchievement(String emoji, String title) {
        this.emoji = emoji;
        this.title = title;
    }

    @Override
    public String toString() {
        return emoji + " " + title;
    }
}