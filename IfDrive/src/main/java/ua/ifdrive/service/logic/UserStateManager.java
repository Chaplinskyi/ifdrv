package ua.ifdrive.service.logic;

import org.springframework.stereotype.Service;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class UserStateManager {

    // Зберігаємо стани: ChatID -> State
    private final ConcurrentHashMap<Long, String> userStates = new ConcurrentHashMap<>();

    // Константи станів
    public static final String WAITING_FOR_SUPPORT_MESSAGE = "WAITING_SUPPORT";

    public void setUserState(Long chatId, String state) {
        userStates.put(chatId, state);
    }

    public String getUserState(Long chatId) {
        return userStates.getOrDefault(chatId, "IDLE"); // IDLE - значить нічого не робить
    }

    public void clearUserState(Long chatId) {
        userStates.remove(chatId);
    }
}