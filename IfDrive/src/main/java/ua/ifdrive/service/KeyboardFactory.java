package ua.ifdrive.service;

import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.api.objects.webapp.WebAppInfo;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;

import java.util.ArrayList;
import java.util.List;

@Component
public class KeyboardFactory {

    public ReplyKeyboardMarkup getMainKeyboard(String webAppUrl) {
        ReplyKeyboardMarkup keyboardMarkup = new ReplyKeyboardMarkup();
        keyboardMarkup.setResizeKeyboard(true);
        keyboardMarkup.setOneTimeKeyboard(false);
        keyboardMarkup.setIsPersistent(true);

        List<KeyboardRow> keyboard = new ArrayList<>();

        // РЯД 1: Карта
        KeyboardRow row1 = new KeyboardRow();
        KeyboardButton mapButton = new KeyboardButton("🗺 Відкрити карту міста");
        mapButton.setWebApp(new WebAppInfo(webAppUrl));
        row1.add(mapButton);

        // РЯД 2: Попутка і SOS
        KeyboardRow row2 = new KeyboardRow();
        row2.add(new KeyboardButton("🚗 Попутка"));
        row2.add(new KeyboardButton("🆘 SOS Допомога")); // ! Зверніть увагу на текст

        // РЯД 3: Профіль і Адмін
        KeyboardRow row3 = new KeyboardRow();
        row3.add(new KeyboardButton("👤 Мій Профіль"));
        row3.add(new KeyboardButton("📞 Зв'язок з Адміном")); // ! Зверніть увагу на текст

        keyboard.add(row1);
        keyboard.add(row2);
        keyboard.add(row3);

        keyboardMarkup.setKeyboard(keyboard);
        return keyboardMarkup;
    }
}