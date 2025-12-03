package ua.ifdrive.service.logic;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SmartParser {

    // Патерн для часу (15:30, 9.00, 09 00, 9-00)
    private static final Pattern TIME_PATTERN = Pattern.compile("(\\d{1,2})[:.,\\s-](\\d{2})");

    // --- ОНОВЛЕНІ ПАТЕРНИ ---
    // Тепер розуміє: "м", "міс", "місце", "чол", "людей"
    // (?iu) вмикає ігнорування регістру для кирилиці
    private static final Pattern SEATS_PATTERN = Pattern.compile("(?iu)(\\d+)\\s*(м|міс\\w*|чол\\w*|люд\\w*|пасаж\\w*)");

    // Тепер розуміє: "гр", "грн", "гривень", "uah"
    private static final Pattern PRICE_PATTERN = Pattern.compile("(?iu)(\\d+)\\s*(гр\\w*|uah)");

    /**
     * Парсинг часу (Без змін)
     */
    public ParseResult<LocalDateTime> parseDateTime(String text) {
        text = text.toLowerCase().trim();
        LocalDate date = LocalDate.now();

        if (text.contains("завтра")) {
            date = date.plusDays(1);
        } else if (text.contains("післязавтра")) {
            date = date.plusDays(2);
        }

        Matcher matcher = TIME_PATTERN.matcher(text);
        if (matcher.find()) {
            try {
                int hours = Integer.parseInt(matcher.group(1));
                int minutes = Integer.parseInt(matcher.group(2));

                if (hours > 23 || minutes > 59) {
                    return new ParseResult<>(null, "❌ Некоректний час (00:00 - 23:59).");
                }

                LocalTime time = LocalTime.of(hours, minutes);
                LocalDateTime result = LocalDateTime.of(date, time);

                if (result.isBefore(LocalDateTime.now())) {
                    return new ParseResult<>(null, "⏳ Цей час вже минув. Вкажіть майбутній час.");
                }

                return new ParseResult<>(result, null);
            } catch (Exception e) {
                return new ParseResult<>(null, "❌ Помилка обробки часу.");
            }
        }

        return new ParseResult<>(null, "🤷‍♂️ Не зрозумів час. Напишіть у форматі: 'Сьогодні 18:00' або 'Завтра 09:30'.");
    }

    /**
     * Парсинг коментаря (ОНОВЛЕНИЙ)
     */
    public String parseDetails(String text) {
        StringBuilder result = new StringBuilder();
        boolean foundSomething = false; // Прапорець, чи знайшли ми хоч щось

        // 1. Шукаємо місця
        Matcher seatsMatcher = SEATS_PATTERN.matcher(text);
        if (seatsMatcher.find()) {
            // seatsMatcher.group(1) - це число (напр. "1")
            result.append("💺 ").append(seatsMatcher.group(1)).append(" місц.  ");
            foundSomething = true;
        }

        // 2. Шукаємо ціну
        Matcher priceMatcher = PRICE_PATTERN.matcher(text);
        if (priceMatcher.find()) {
            // priceMatcher.group(1) - це число (напр. "20")
            result.append("💰 ").append(priceMatcher.group(1)).append(" грн");
            foundSomething = true;
        } else if (text.toLowerCase().contains("безкоштовно")) {
            result.append("💰 Безкоштовно");
            foundSomething = true;
        }

        // 3. Якщо парсер нічого не зрозумів - повертаємо текст як є
        if (!foundSomething) {
            return text;
        }

        return result.toString();
    }

    // Клас-обгортка
    public record ParseResult<T>(T value, String errorMessage) {
        public boolean isSuccess() { return errorMessage == null; }
    }

    // Форматування дати
    public String formatDateTime(LocalDateTime dt) {
        LocalDate today = LocalDate.now();
        LocalDate tomorrow = today.plusDays(1);

        String dayPrefix;
        if (dt.toLocalDate().equals(today)) dayPrefix = "Сьогодні";
        else if (dt.toLocalDate().equals(tomorrow)) dayPrefix = "Завтра";
        else dayPrefix = dt.format(DateTimeFormatter.ofPattern("dd.MM"));

        return dayPrefix + " " + dt.format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    /**
     * Парсинг збереженого рядка назад у дату (для Scheduler)
     * "Сьогодні 18:00" -> LocalDateTime
     */
    public LocalDateTime parseStoredString(String storedTime) {
        try {
            String[] parts = storedTime.split(" ");
            if (parts.length < 2) return LocalDateTime.now().plusDays(1); // Якщо формат битий, не чіпаємо

            String dayPart = parts[0]; // "Сьогодні", "Завтра" або "12.05"
            String timePart = parts[1]; // "18:00"

            LocalDate date;
            if (dayPart.equalsIgnoreCase("Сьогодні")) {
                date = LocalDate.now();
            } else if (dayPart.equalsIgnoreCase("Завтра")) {
                date = LocalDate.now().plusDays(1);
            } else {
                // Пробуємо розпарсити дату "12.05"
                date = LocalDate.parse(dayPart + "." + LocalDate.now().getYear(), DateTimeFormatter.ofPattern("dd.MM.yyyy"));
            }

            LocalTime time = LocalTime.parse(timePart, DateTimeFormatter.ofPattern("HH:mm"));
            return LocalDateTime.of(date, time);
        } catch (Exception e) {
            // Якщо не вдалося розпарсити, повертаємо час у майбутньому, щоб заявку випадково не видалило
            return LocalDateTime.now().plusDays(7);
        }
    }
}