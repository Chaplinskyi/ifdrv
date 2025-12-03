package ua.ifdrive.service.logic;

import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.methods.updatingmessages.EditMessageText;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import ua.ifdrive.entity.Ride;
import ua.ifdrive.entity.User;
import ua.ifdrive.entity.enums.RideType;
import ua.ifdrive.repository.RideRepository;
import ua.ifdrive.repository.UserRepository;
import ua.ifdrive.service.TelegramBot;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RideService {

    private final RideRepository rideRepository;
    private final UserRepository userRepository;
    private final UserStateManager userStateManager;

    private final LocationService locationService; // Додай в поля і конструктор

    private final SmartParser smartParser;

    private final Map<Long, RideDraft> drafts = new ConcurrentHashMap<>();

    // 🔥 НОВЕ: Зберігаємо сесію перегляду (хто яку сторінку дивиться)
    private final Map<Long, RideSearchSession> searchSessions = new ConcurrentHashMap<>();

    // Константи станів Wizard
    public static final String STATE_ROLE = "RIDE_ROLE";
    public static final String STATE_FROM = "RIDE_FROM";
    public static final String STATE_TO = "RIDE_TO";
    public static final String STATE_TIME = "RIDE_TIME";
    public static final String STATE_COMMENT = "RIDE_COMMENT";

    // --- 1. WIZARD (Створення) - Без змін ---
    public SendMessage startCreation(Long chatId) {
        // --- 🛡 ANTI-SPAM CHECK ---
        List<Ride> myActiveRides = rideRepository.findAllByUserIdAndIsActiveTrue(chatId);
        if (myActiveRides.size() >= 2) {
            return createMessage(chatId, "🚫 **Ліміт заявок вичерпано!**\n\nУ вас вже є 2 активні поїздки. Будь ласка, видаліть старі через меню \"📂 Мої заявки\" або дочекайтеся їх завершення.", null);
        }

        drafts.put(chatId, new RideDraft());
        userStateManager.setUserState(chatId, STATE_ROLE);
        return createMessage(chatId, "🚗 **Створення заявки**\n\nХто ви?", List.of("🚙 Я Водій", "🙋‍♂️ Я Пасажир", "❌ Скасувати"));
    }

    public SendMessage processInput(Long chatId, String text) {
        RideDraft draft = drafts.get(chatId);
        String state = userStateManager.getUserState(chatId);

        // Кнопка скасування працює завжди
        if (text.equals("❌ Скасувати")) {
            stopSession(chatId);
            return createMessage(chatId, "Створення скасовано.", null);
        }

        switch (state) {
            case STATE_ROLE:
                if (text.equals("🚙 Я Водій")) draft.type = RideType.DRIVER;
                else if (text.equals("🙋‍♂️ Я Пасажир")) draft.type = RideType.PASSENGER;
                else return createMessage(chatId, "Будь ласка, оберіть варіант кнопкою.", null);

                userStateManager.setUserState(chatId, STATE_FROM);
                // Тут ми просимо написати текст, бо кнопок на всі села не напасешся
                return createMessage(chatId, "📍 **Звідки виїжджаємо?**\n\nНапишіть назву населеного пункту (наприклад: Тлумач, Клубівці).", List.of("❌ Скасувати"));

            case STATE_FROM:
                // 1. Валідація через Fuzzy Search
                LocationService.SearchResult resultFrom = locationService.validateLocation(text);

                if (resultFrom.type() == LocationService.ResultType.SUCCESS) {
                    // Успіх! Зберігаємо ОФІЦІЙНУ назву з бази (а не те, що ввів юзер)
                    draft.from = resultFrom.foundName();

                    userStateManager.setUserState(chatId, STATE_TO);
                    return createMessage(chatId, "✅ Прийнято: **" + resultFrom.foundName() + "**\n\n🏁 **Куди їдемо?**", List.of("❌ Скасувати"));

                } else if (resultFrom.type() == LocationService.ResultType.SUGGESTION_NEEDED) {
                    // Бот сумнівається. Показуємо варіанти кнопками.
                    // Коли юзер натисне кнопку, цей же метод спрацює знову і потрапить в SUCCESS.
                    return createMessage(chatId, "🤔 Можливо, ви мали на увазі:", resultFrom.suggestions());

                } else {
                    // Нічого схожого не знайдено
                    return createMessage(chatId, "❌ Такого населеного пункту не знайдено в нашій базі.\nПеревірте помилки і спробуйте ще раз.", List.of("❌ Скасувати"));
                }

            case STATE_TO:
                // 1. Валідація Куди
                LocationService.SearchResult resultTo = locationService.validateLocation(text);

                if (resultTo.type() == LocationService.ResultType.SUCCESS) {
                    draft.to = resultTo.foundName();

                    userStateManager.setUserState(chatId, STATE_TIME);
                    return createMessage(chatId, "✅ Прийнято: **" + resultTo.foundName() + "**\n\n🕒 **Коли виїзд?**\n(Напишіть час, наприклад: Сьогодні 18:30)", List.of("❌ Скасувати"));

                } else if (resultTo.type() == LocationService.ResultType.SUGGESTION_NEEDED) {
                    return createMessage(chatId, "🤔 Можливо, ви мали на увазі:", resultTo.suggestions());

                } else {
                    return createMessage(chatId, "❌ Не знайдено. Спробуйте написати коректніше.", List.of("❌ Скасувати"));
                }

            case STATE_TIME:
                // ВАЛІДАЦІЯ ЧАСУ
                SmartParser.ParseResult<LocalDateTime> timeResult = smartParser.parseDateTime(text);

                if (timeResult.isSuccess()) {
                    // Зберігаємо красивий відформатований рядок (Сьогодні 18:30)
                    draft.time = smartParser.formatDateTime(timeResult.value());

                    userStateManager.setUserState(chatId, STATE_COMMENT);

                    String hint = (draft.type == RideType.DRIVER) ? "кількість місць і ціну" : "скільки вас людей";
                    return createMessage(chatId, "✅ Час прийнято: **" + draft.time + "**\n\n💬 **Деталі поїздки**\nВкажіть " + hint + ".\n(Наприклад: 2 місця по 50 грн)", List.of("❌ Скасувати"));
                } else {
                    // Повертаємо конкретну помилку парсера
                    return createMessage(chatId, timeResult.errorMessage(), List.of("❌ Скасувати"));
                }

            case STATE_COMMENT:
                // "РОЗУМНИЙ" ПАРСИНГ КОМЕНТАРЯ
                // Якщо юзер написав "2 місця 50", ми переробимо це в "💺 2 місць 💰 50 грн"
                // Якщо написав "Їду з собакою", лишиться "Їду з собакою"
                String formattedComment = smartParser.parseDetails(text);

                draft.comment = formattedComment;
                saveRide(chatId, draft);
                stopSession(chatId);
                return createMessage(chatId, "✅ **Заявку успішно опубліковано!**", null);
        }

        return createMessage(chatId, "Помилка стану. Натисніть /start", null);
    }

    private void saveRide(Long chatId, RideDraft draft) {
        Ride ride = new Ride();
        ride.setUserId(chatId);
        ride.setType(draft.type);
        ride.setRouteFrom(draft.from);
        ride.setRouteTo(draft.to);
        ride.setDepartureTime(draft.time);
        ride.setComment(draft.comment);
        rideRepository.save(ride);
    }

    // --- 2. ПОШУК (КАРУСЕЛЬ) ---

    // Крок 1: Питаємо, кого шукаємо (фільтр)
    public SendMessage startSearch(Long chatId) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId);
        msg.setText("🔍 **Кого ви хочете знайти?**");
        msg.setParseMode("Markdown");

        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        List<InlineKeyboardButton> row = new ArrayList<>();
        row.add(createInlineButton("🚙 Водіїв", "SEARCH_WANT_DRIVER"));
        row.add(createInlineButton("🙋‍♂️ Пасажирів", "SEARCH_WANT_PASSENGER"));

        rows.add(row);
        markup.setKeyboard(rows);
        msg.setReplyMarkup(markup);

        return msg;
    }

    // Крок 2: Ініціалізуємо пошук і показуємо першу картку
    public void initSearchSession(Long chatId, RideType typeLookingFor, TelegramBot bot) {
        // Знаходимо всі заявки потрібного типу
        List<Ride> rides = rideRepository.findAllByIsActiveTrueOrderByIdDesc().stream()
                .filter(r -> r.getType() == typeLookingFor)
//                .filter(r -> !r.getUserId().equals(chatId)) // Не показувати свої -----------------------------------------------------------------------
                .collect(Collectors.toList());

        if (rides.isEmpty()) {
            sendSimpleMessage(chatId, "🤷‍♂️ На жаль, активних заявок у цій категорії зараз немає.", bot);
            return;
        }

        // Створюємо нову сесію
        RideSearchSession session = new RideSearchSession();
        session.foundRides = rides;
        session.currentIndex = 0;
        searchSessions.put(chatId, session);

        // Показуємо першу картку (як нове повідомлення)
        sendRideCard(chatId, session, bot, false);
    }

    // Крок 3: Гортання (Next/Prev)
    public void handleNavigation(Long chatId, String direction, Integer messageId, TelegramBot bot) {
        RideSearchSession session = searchSessions.get(chatId);
        if (session == null) {
            sendSimpleMessage(chatId, "❌ Сесія застаріла. Почніть пошук знову.", bot);
            return;
        }

        // Змінюємо індекс
        if (direction.equals("NEXT")) {
            session.currentIndex++;
            if (session.currentIndex >= session.foundRides.size()) session.currentIndex = 0; // По колу
        } else if (direction.equals("PREV")) {
            session.currentIndex--;
            if (session.currentIndex < 0) session.currentIndex = session.foundRides.size() - 1; // По колу
        }

        // Оновлюємо те саме повідомлення (true)
        session.lastMessageId = messageId;
        sendRideCard(chatId, session, bot, true);
    }



    // --- ВІДОБРАЖЕННЯ КАРТКИ ---
    private void sendRideCard(Long chatId, RideSearchSession session, TelegramBot bot, boolean isEdit) {
        Ride ride = session.foundRides.get(session.currentIndex);

        // Анонімізація ID
        String shortId = String.valueOf(ride.getUserId());
        if (shortId.length() > 4) shortId = shortId.substring(shortId.length() - 4);

        String anonName = (ride.getType() == RideType.DRIVER) ? "Водій #" + shortId : "Пасажир #" + shortId;
        String icon = (ride.getType() == RideType.DRIVER) ? "🚙" : "🙋‍♂️";

        // Текст картки
        String text = String.format("""
                %s **%s**
                📍 %s ➝ %s
                🕒 %s
                💬 %s
                
                📄 Картка %d з %d
                """,
                icon, anonName,
                ride.getRouteFrom(), ride.getRouteTo(),
                ride.getDepartureTime(), ride.getComment(),
                session.currentIndex + 1, session.foundRides.size());

        // --- СТВОРЕННЯ КНОПОК ---
        InlineKeyboardMarkup markup = new InlineKeyboardMarkup();
        List<List<InlineKeyboardButton>> rows = new ArrayList<>();

        // Ряд 1: Контакт
        List<InlineKeyboardButton> row1 = new ArrayList<>();
        row1.add(createInlineButton("📞 Зв'язатись / Бронювати", "RIDE_CONTACT_" + ride.getId()));
        rows.add(row1);

        // Ряд 2: Навігація (тільки якщо більше 1 заявки)
        if (session.foundRides.size() > 1) {
            List<InlineKeyboardButton> row2 = new ArrayList<>();
            row2.add(createInlineButton("⬅️", "NAV_PREV"));
            // Лічильник (просто кнопка без дії)
            row2.add(createInlineButton((session.currentIndex + 1) + "/" + session.foundRides.size(), "NO_ACTION"));
            row2.add(createInlineButton("➡️", "NAV_NEXT"));
            rows.add(row2);
        }

        // ❗️❗️❗️ ОСЬ ЦЬОГО РЯДКА НЕ ВИСТАЧАЛО ❗️❗️❗️
        markup.setKeyboard(rows);

        // Відправка або Редагування
        if (isEdit) {
            EditMessageText edit = new EditMessageText();
            edit.setChatId(chatId);
            edit.setMessageId(session.lastMessageId);
            edit.setText(text);
            edit.setParseMode("Markdown");
            edit.setReplyMarkup(markup);
            try { bot.execute(edit); } catch (TelegramApiException e) { e.printStackTrace(); }
        } else {
            SendMessage msg = new SendMessage();
            msg.setChatId(chatId);
            msg.setText(text);
            msg.setParseMode("Markdown");
            msg.setReplyMarkup(markup);
            try {
                // Зберігаємо ID повідомлення, щоб потім його редагувати
                var sentMsg = bot.execute(msg);
                session.lastMessageId = sentMsg.getMessageId();
            } catch (TelegramApiException e) {
                e.printStackTrace();
            }
        }
    }

    // --- 3. МОЇ ЗАЯВКИ (Лишаємо списком, їх зазвичай мало) ---
    public void sendMyRides(Long chatId, TelegramBot bot) {
        List<Ride> rides = rideRepository.findAllByUserIdAndIsActiveTrue(chatId);
        if (rides.isEmpty()) {
            sendSimpleMessage(chatId, "📂 У вас немає активних заявок.", bot);
            return;
        }
        sendSimpleMessage(chatId, "📂 **Ваші активні заявки:**", bot);
        for (Ride ride : rides) {
            String text = String.format("📍 %s ➝ %s\n🕒 %s\n💬 %s",
                    ride.getRouteFrom(), ride.getRouteTo(), ride.getDepartureTime(), ride.getComment());
            SendMessage msg = new SendMessage();
            msg.setChatId(chatId);
            msg.setText(text);
            msg.setParseMode("Markdown");
            InlineKeyboardMarkup mk = new InlineKeyboardMarkup();
            List<List<InlineKeyboardButton>> rows = new ArrayList<>();
            List<InlineKeyboardButton> row = new ArrayList<>();
            row.add(createInlineButton("❌ Закрити заявку", "RIDE_DELETE_" + ride.getId()));
            rows.add(row);
            mk.setKeyboard(rows);
            msg.setReplyMarkup(mk);
            try { bot.execute(msg); } catch (TelegramApiException e) { e.printStackTrace(); }
        }
    }

    // --- ОБРОБКА КОНТАКТУ ТА ВИДАЛЕННЯ ---
    public void processCallback(Long chatId, String data, Integer messageId, TelegramBot bot) {

        // Логіка кнопки "Зв'язатись"
        if (data.startsWith("RIDE_CONTACT_")) {
            Long rideId = Long.parseLong(data.replace("RIDE_CONTACT_", ""));
            rideRepository.findById(rideId).ifPresentOrElse(ride -> {
                User author = userRepository.findById(ride.getUserId()).orElse(null);

                if (author != null) {
                    String contactLink;
                    String displayName = (author.getUsername() != null) ? "@" + author.getUsername() : "Профіль автора";

                    // Якщо є нікнейм - даємо його, якщо ні - формуємо посилання на ID
                    if (author.getUsername() != null && !author.getUsername().isEmpty()) {
                        contactLink = "@" + author.getUsername();
                    } else {
                        // Це "Магічне посилання", яке працює завжди
                        contactLink = String.format("[%s](tg://user?id=%d)", "Написати в особисті", author.getChatId());
                    }

                    String responseText = String.format("📞 **Контакт для зв'язку:**\n%s\n\n(Домовтесь про деталі в особистих повідомленнях)", contactLink);

                    sendSimpleMessage(chatId, responseText, bot);
                }
            }, () -> sendSimpleMessage(chatId, "❌ Заявка не знайдена або видалена.", bot));
        }

        // Логіка видалення (без змін)
        if (data.startsWith("RIDE_DELETE_")) {
            Long rideId = Long.parseLong(data.replace("RIDE_DELETE_", ""));
            rideRepository.findById(rideId).ifPresent(ride -> {
                if (ride.getUserId().equals(chatId)) {
                    ride.setActive(false);
                    rideRepository.save(ride);

                    // Видаляємо повідомлення з кнопками, щоб не засмічувати чат
                    EditMessageText edit = new EditMessageText();
                    edit.setChatId(chatId);
                    edit.setMessageId(messageId);
                    edit.setText("✅ Заявку успішно закрито.");
                    try { bot.execute(edit); } catch (TelegramApiException e) { e.printStackTrace(); }
                }
            });
        }
    }

    // --- UTILS ---
    private void stopSession(Long chatId) {
        drafts.remove(chatId);
        userStateManager.clearUserState(chatId);
    }

    private InlineKeyboardButton createInlineButton(String text, String data) {
        InlineKeyboardButton btn = new InlineKeyboardButton();
        btn.setText(text);
        btn.setCallbackData(data);
        return btn;
    }

    private SendMessage createMessage(Long chatId, String text, List<String> buttons) {
        SendMessage message = new SendMessage();
        message.setChatId(chatId);
        message.setText(text);
        message.setParseMode("Markdown");
        if (buttons != null) {
            ReplyKeyboardMarkup markup = new ReplyKeyboardMarkup();
            markup.setResizeKeyboard(true);
            markup.setOneTimeKeyboard(true);
            List<KeyboardRow> rows = new ArrayList<>();
            KeyboardRow row = new KeyboardRow();
            for (String btn : buttons) row.add(btn);
            rows.add(row);
            markup.setKeyboard(rows);
            message.setReplyMarkup(markup);
        }
        return message;
    }

    private void sendSimpleMessage(Long chatId, String text, TelegramBot bot) {
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId);
        msg.setText(text);
        msg.setParseMode("Markdown");
        try { bot.execute(msg); } catch (TelegramApiException e) { e.printStackTrace(); }
    }

    @Data
    private static class RideDraft {
        RideType type;
        String from, to, time, comment;
    }

    // Внутрішній клас для сесії пошуку
    @Data
    private static class RideSearchSession {
        List<Ride> foundRides;
        int currentIndex;
        Integer lastMessageId;
    }
}