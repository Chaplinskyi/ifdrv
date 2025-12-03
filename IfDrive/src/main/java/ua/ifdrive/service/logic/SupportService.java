package ua.ifdrive.service.logic;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import ua.ifdrive.entity.SupportMessage;
import ua.ifdrive.entity.User;
import ua.ifdrive.repository.SupportMessageRepository;
import ua.ifdrive.repository.UserRepository;
import ua.ifdrive.service.TelegramBot;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SupportService {

    private final UserRepository userRepository;
    private final SupportMessageRepository messageRepository;

    // ID вашого чату або каналу адмінів (додайте в application.properties: admin.chat.id=ВАШ_ID)
    @Value("${admin.chat.id}")
    private Long adminChatId;

    public String processSupportRequest(Long chatId) {
        // 1. Знаходимо або створюємо юзера
        User user = userRepository.findById(chatId).orElseGet(() -> {
            User newUser = new User();
            newUser.setChatId(chatId);
            return userRepository.save(newUser);
        });

        // 2. Перевірка на спам (1 година)
        if (user.getLastSupportRequestAt() != null) {
            // ChronoUnit.MINUTES рахує різнІицю в хвилинах між датами
            long minutesSinceLast = ChronoUnit.MINUTES.between(user.getLastSupportRequestAt(), LocalDateTime.now());

            if (minutesSinceLast < 60) {
                return "⏳ Ви вже надсилали повідомлення недавно. Наступне можна через " + (60 - minutesSinceLast) + " хв.";
            }
        }

        return "OK"; // Дозвіл отримано
    }

    public void sendSupportMessage(Long chatId, String text, TelegramBot bot) {
        // 1. Зберігаємо в БД
        messageRepository.save(new SupportMessage(chatId, text));

        // 2. Оновлюємо час останнього запиту юзера
        // Тут ми впевнені, що юзер є, бо пройшли перевірку вище
        Optional<User> userOptional = userRepository.findById(chatId);
        if (userOptional.isPresent()) {
            User user = userOptional.get();
            user.setLastSupportRequestAt(LocalDateTime.now());
            userRepository.save(user);
        }

        // 3. Відправляємо адміну в Telegram
        try {
            SendMessage adminMsg = new SendMessage();
            // Якщо adminChatId не вказано в налаштуваннях, відправляємо самому собі (для тесту)
            String targetChatId = (adminChatId != null) ? String.valueOf(adminChatId) : String.valueOf(chatId);

            adminMsg.setChatId(targetChatId);
            adminMsg.setText("📩 <b>Нове повідомлення підтримки!</b>\n\nВід: ID " + chatId + "\nТекст: " + text);
            adminMsg.setParseMode("HTML");
            bot.execute(adminMsg);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}