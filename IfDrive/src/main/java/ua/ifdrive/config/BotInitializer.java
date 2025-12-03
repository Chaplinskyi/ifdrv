package ua.ifdrive.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.api.methods.commands.SetMyCommands;
import org.telegram.telegrambots.meta.api.objects.commands.BotCommand;
import org.telegram.telegrambots.meta.api.objects.commands.scope.BotCommandScopeDefault;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;
import ua.ifdrive.service.TelegramBot;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class BotInitializer {

    private final TelegramBot bot;

    @EventListener({ContextRefreshedEvent.class})
    public void init() throws TelegramApiException {
        TelegramBotsApi telegramBotsApi = new TelegramBotsApi(DefaultBotSession.class);
        try {
            telegramBotsApi.registerBot(bot);
            log.info("✅ Бот зареєстрований!");

            // --- ДОДАЄМО СИНЮ КНОПКУ МЕНЮ ---
            createMenuButton();

        } catch (TelegramApiException e) {
            log.error("❌ Помилка ініціалізації: " + e.getMessage());
        }
    }

    private void createMenuButton() {
        List<BotCommand> listOfCommands = new ArrayList<>();

        // Тут описуємо команди, які будуть у випадаючому списку
        listOfCommands.add(new BotCommand("/start", "🔄 Перезапустити бота"));
        listOfCommands.add(new BotCommand("/menu", "📱 Показати кнопки меню"));
        listOfCommands.add(new BotCommand("/profile", "👤 Мій профіль"));
        listOfCommands.add(new BotCommand("/sos", "🆘 Екстрена допомога"));
        listOfCommands.add(new BotCommand("/help", "ℹ️ Інструкція"));

        try {
            bot.execute(new SetMyCommands(listOfCommands, new BotCommandScopeDefault(), null));
            log.info("✅ Кнопка 'Меню' успішно оновлена!");
        } catch (TelegramApiException e) {
            log.error("❌ Не вдалося створити кнопку меню: " + e.getMessage());
        }
    }
}