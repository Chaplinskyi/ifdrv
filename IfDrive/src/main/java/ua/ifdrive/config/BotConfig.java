package ua.ifdrive.config;

import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
@Data
public class BotConfig {

    @Value("${telegram.bot.username}")
    private String botUsername;

    @Value("${telegram.bot.token}")
    private String botToken;

    // Тимчасова URL для WebApp (поки немає фронтенду, ставимо заглушку або Google)
    // У майбутньому тут буде: https://your-domain.com/webapp
    @Value("${telegram.webapp.url}")
    private String webAppUrl;
}