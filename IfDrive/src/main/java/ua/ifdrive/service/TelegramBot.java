package ua.ifdrive.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import ua.ifdrive.config.BotConfig;
import ua.ifdrive.entity.User;
import ua.ifdrive.entity.enums.UserAchievement;
import ua.ifdrive.entity.enums.UserRole;
import ua.ifdrive.repository.UserRepository;
import ua.ifdrive.service.logic.ParkingImportService;
import ua.ifdrive.service.logic.RideService;
import ua.ifdrive.service.logic.SupportService;
import ua.ifdrive.service.logic.UserStateManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Slf4j
@Component
public class TelegramBot extends TelegramLongPollingBot {

    private final BotConfig config;
    private final KeyboardFactory keyboardFactory;
    private final UserStateManager userStateManager;
    private final UserRepository userRepository;
    private final SupportService supportService;
    private final RideService rideService;
    private final ParkingImportService parkingImportService;

    public TelegramBot(BotConfig config, KeyboardFactory keyboardFactory, UserStateManager userStateManager,
                       UserRepository userRepository, SupportService supportService, RideService rideService, ParkingImportService parkingImportService) {
        super(config.getBotToken());
        this.config = config;
        this.keyboardFactory = keyboardFactory;
        this.userStateManager = userStateManager;
        this.userRepository = userRepository;
        this.supportService = supportService;
        this.rideService = rideService;
        this.parkingImportService = parkingImportService;
        log.info("🤖 IF.Drive Bot запущено!");
    }

    @Override
    public String getBotUsername() {
        return config.getBotUsername();
    }

    @Override
    public void onUpdateReceived(Update update) {

        // 1. ОБРОБКА CALLBACK (КНОПКИ ПІД ПОВІДОМЛЕННЯМ)
        if (update.hasCallbackQuery()) {
            String callbackData = update.getCallbackQuery().getData();
            long chatId = update.getCallbackQuery().getMessage().getChatId();
            Integer messageId = update.getCallbackQuery().getMessage().getMessageId();
            String callbackId = update.getCallbackQuery().getId();

            // Відповідаємо Телеграму, щоб не крутився годинник
            answerCallbackQuery(callbackId);

            if (callbackData.equals("SEARCH_WANT_DRIVER")) {
                rideService.initSearchSession(chatId, ua.ifdrive.entity.enums.RideType.DRIVER, this);
            } else if (callbackData.equals("SEARCH_WANT_PASSENGER")) {
                rideService.initSearchSession(chatId, ua.ifdrive.entity.enums.RideType.PASSENGER, this);
            } else if (callbackData.equals("NAV_PREV")) {
                rideService.handleNavigation(chatId, "PREV", messageId, this);
            } else if (callbackData.equals("NAV_NEXT")) {
                rideService.handleNavigation(chatId, "NEXT", messageId, this);
            } else if (callbackData.startsWith("RIDE_")) {
                rideService.processCallback(chatId, callbackData, messageId, this);
            }
            return;
        }

        // 2. ОБРОБКА ТЕКСТУ
        if (update.hasMessage() && update.getMessage().hasText()) {
            String messageText = update.getMessage().getText();
            long chatId = update.getMessage().getChatId();

            // Отримуємо і ім'я, і нікнейм (безпечно)
            String firstName = update.getMessage().getFrom().getFirstName();
            String userName = update.getMessage().getFrom().getUserName();

            log.info("📩 User: {} | Text: {}", firstName, messageText);

            String currentState = userStateManager.getUserState(chatId);

            // --- БЛОК АДМІН (SOS) ---
            if (currentState.equals(UserStateManager.WAITING_FOR_SUPPORT_MESSAGE)) {

                // ! ПЕРЕВІРКА: Чи це випадково не кнопка меню?
                if (isNavigationCommand(messageText)) {
                    // Якщо це кнопка - скасовуємо режим підтримки
                    userStateManager.clearUserState(chatId);
                    // І НЕ робимо return, щоб код пішов униз до switch і виконав цю кнопку
                } else {
                    // Якщо це справжній текст - відправляємо адміну
                    supportService.sendSupportMessage(chatId, messageText, this);
                    userStateManager.clearUserState(chatId);
                    sendMessageWithKeyboard(chatId, "✅ Повідомлення надіслано! Адміністратор відповість вам особисто.");
                    return; // Зупиняємось, бо це був текст для адміна
                }
            }

            // --- БЛОК WIZARD (Створення заявки) ---
            if (currentState.startsWith("RIDE_")) {
                // Тут теж можна додати перевірку на вихід, якщо юзер натисне "Головне меню"
                if (messageText.equals("🔙 Головне меню") || messageText.equals("/start")) {
                    userStateManager.clearUserState(chatId);
                    // Йдемо далі до switch, щоб виконати команду меню
                } else {
                    SendMessage response = rideService.processInput(chatId, messageText);
                    if (response.getReplyMarkup() == null) {
                        response.setReplyMarkup(keyboardFactory.getMainKeyboard(config.getWebAppUrl()));
                    }
                    executeMessage(response);
                    return;
                }
            }

            // --- ГОЛОВНИЙ SWITCH (КНОПКИ) ---
            switch (messageText) {
                case "/start":
                    startCommandReceived(chatId, firstName, userName);
                    break;

                case "/menu":
                    sendMessageWithKeyboard(chatId, "🎛 Головне меню:");
                    break;

                // --- 🚗 ПОПУТКА ---
                case "🚗 Попутка":
                    sendRideMenu(chatId);
                    break;

                case "➕ Подати заявку":
                    executeMessage(rideService.startCreation(chatId));
                    break;

                case "🔍 Переглянути заявки":
                    executeMessage(rideService.startSearch(chatId));
                    break;

                case "📂 Мої заявки":
                    rideService.sendMyRides(chatId, this);
                    break;

                case "🔙 Головне меню":
                    sendMessageWithKeyboard(chatId, "Ви повернулися в головне меню.");
                    break;

                // --- 🆘 SOS ---
                case "🆘 SOS Допомога":
                    sendMessage(chatId, "🚨 Ви натиснули SOS. Цей розділ в розробці (додамо геолокацію пізніше).");
                    break;

                // --- 👤 ПРОФІЛЬ ---
                case "👤 Мій Профіль":
                    showUserProfile(chatId);
                    break;

                // --- 📞 АДМІН ---
                case "📞 Зв'язок з Адміном":
                    String result = supportService.processSupportRequest(chatId);
                    if (result.equals("OK")) {
                        userStateManager.setUserState(chatId, UserStateManager.WAITING_FOR_SUPPORT_MESSAGE);
                        sendMessage(chatId, "✍️ Напишіть ваше повідомлення для адміністратора одним текстом.");
                    } else {
                        sendMessage(chatId, result);
                    }
                    break;

                case "/import_parking":
                    sendMessage(chatId, "⏳ Починаю імпорт даних з OpenStreetMap... Зачекайте.");
                    // Цю операцію краще робити в окремому потоці, але для тесту можна і так
                    new Thread(() -> {
                        String report = parkingImportService.importParkingFromOSM(); // Тобі треба додати цей сервіс в TelegramBot
                        sendMessage(chatId, report);
                    }).start();
                    break;

                default:
                    // Якщо текст не розпізнано, і це не команда меню
                    log.info("Невідома команда від {}: {}", userName, messageText);
                    sendMessage(chatId, "🤔 Я не розумію. Скористайтеся меню.");
                    break;
            }
        }
    }

    // --- ДОПОМІЖНІ МЕТОДИ ---

    // ! НОВИЙ МЕТОД: Перевіряє, чи текст є кнопкою меню
    private boolean isNavigationCommand(String text) {
        return text.equals("/start") ||
                text.equals("/menu") ||
                text.equals("🚗 Попутка") ||
                text.equals("🆘 SOS Допомога") ||
                text.equals("👤 Мій Профіль") ||
                text.equals("📞 Зв'язок з Адміном") ||
                text.equals("➕ Подати заявку") ||
                text.equals("🔍 Переглянути заявки") ||
                text.equals("📂 Мої заявки") ||
                text.equals("🔙 Головне меню");
    }

    private void answerCallbackQuery(String callbackId) {
        org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery answer = new org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery();
        answer.setCallbackQueryId(callbackId);
        try {
            execute(answer);
        } catch (TelegramApiException e) {
            // Ігноруємо помилки відповіді
        }
    }

    private void sendRideMenu(long chatId) {
        SendMessage msg = new SendMessage();
        msg.setChatId(String.valueOf(chatId));
        msg.setText("🚖 **Розділ Попутка**\nОберіть дію:");
        msg.setParseMode("Markdown");
        ReplyKeyboardMarkup markup = new ReplyKeyboardMarkup();
        markup.setResizeKeyboard(true);
        List<KeyboardRow> rows = new ArrayList<>();
        KeyboardRow row1 = new KeyboardRow();
        row1.add("➕ Подати заявку");
        row1.add("🔍 Переглянути заявки");
        KeyboardRow row2 = new KeyboardRow();
        row2.add("📂 Мої заявки");
        row2.add("🔙 Головне меню");
        rows.add(row1);
        rows.add(row2);
        markup.setKeyboard(rows);
        msg.setReplyMarkup(markup);
        executeMessage(msg);
    }

    private void showUserProfile(long chatId) {
        User userProfile = userRepository.findById(chatId).orElse(null);
        if (userProfile != null) {
            String rank = getRankByScore(userProfile.getTrustScore());
            String achievementsList = formatAchievements(userProfile.getAchievements());

            String profileText = String.format("""
                            👤 **ВАШ ПРОФІЛЬ**
                            
                            🆔 **ID:** `%d`
                            👤 **Нік:** @%s
                            
                            📊 **Рейтинг:** %d
                            🎖 **Звання:** %s
                            
                            🏆 **Досягнення:**
                            %s
                            """,
                    userProfile.getChatId(),
                    userProfile.getUsername() != null ? userProfile.getUsername() : "Не вказано",
                    userProfile.getTrustScore(),
                    rank,
                    achievementsList
            );
            sendMessage(chatId, profileText);
        } else {
            sendMessage(chatId, "❌ Профіль не знайдено. Натисніть /start");
        }
    }

    private String getRankByScore(int score) {
        if (score < 20) return "🛴 Новачок";
        if (score < 100) return "🚗 Водій";
        if (score < 300) return "🚕 Досвідчений";
        if (score < 1000) return "🏎 Шумахер";
        return "🚀 Легенда Франківська";
    }

    private String formatAchievements(Set<UserAchievement> achievements) {
        if (achievements == null || achievements.isEmpty()) {
            return "Поки що пусто... (Активничай!)";
        }
        StringBuilder sb = new StringBuilder();
        for (UserAchievement achievement : achievements) {
            sb.append(achievement.toString()).append("\n");
        }
        return sb.toString();
    }

    private void startCommandReceived(long chatId, String firstName, String userName) {
        if (userRepository.findById(chatId).isEmpty()) {
            User newUser = new User();
            newUser.setChatId(chatId);
            newUser.setUsername(userName); // Зберігаємо саме нікнейм
            newUser.setRole(UserRole.USER);
            newUser.setTrustScore(10);
            userRepository.save(newUser);
        }
        sendMessageWithKeyboard(chatId, "👋 Привіт, " + firstName + "! Ласкаво просимо в IF.Drive.");
    }

    private void sendMessageWithKeyboard(long chatId, String textToSend) {
        SendMessage message = new SendMessage();
        message.setChatId(String.valueOf(chatId));
        message.setText(textToSend);
        message.setReplyMarkup(keyboardFactory.getMainKeyboard(config.getWebAppUrl()));
        message.setParseMode("Markdown");
        executeMessage(message);
    }

    private void sendMessage(long chatId, String textToSend) {
        SendMessage message = new SendMessage();
        message.setChatId(String.valueOf(chatId));
        message.setText(textToSend);
        message.setParseMode("Markdown");
        executeMessage(message);
    }

    private void executeMessage(SendMessage message) {
        try {
            execute(message);
        } catch (TelegramApiException e) {
            log.error("Error: " + e.getMessage());
        }
    }
}