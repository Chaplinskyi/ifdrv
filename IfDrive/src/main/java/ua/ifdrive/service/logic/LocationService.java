package ua.ifdrive.service.logic;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.xdrop.fuzzywuzzy.FuzzySearch;
import me.xdrop.fuzzywuzzy.model.ExtractedResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class LocationService {

    private final JdbcTemplate jdbcTemplate;

    // Кеш назв міст у пам'яті (щоб не смикати БД при кожній букві)
    private List<String> cachedCityNames;

    @PostConstruct
    public void init() {
        // Завантажуємо всі назви при старті програми
        loadCities();
    }

    private void loadCities() {
        cachedCityNames = jdbcTemplate.queryForList("SELECT name_ukr FROM settlements", String.class);
        log.info("✅ Завантажено {} населених пунктів у кеш пошуку.", cachedCityNames.size());
    }

    /**
     * Головний метод пошуку
     * @param input те, що ввів юзер (напр. "франик")
     * @return Результат пошуку (знайдене слово, список пропозицій або помилка)
     */
    public SearchResult validateLocation(String input) {
        if (cachedCityNames == null || cachedCityNames.isEmpty()) loadCities();

        // 1. Шукаємо топ-3 схожих назв
        // FuzzySearch.extractTop використовує алгоритм Weighted Ratio
        List<ExtractedResult> results = FuzzySearch.extractTop(input, cachedCityNames, 3);

        if (results.isEmpty()) return new SearchResult(ResultType.NOT_FOUND, null, null);

        ExtractedResult bestMatch = results.get(0);

        // --- ЛОГІКА РІШЕННЯ ---

        // 1. Якщо схожість > 85% (майже ідеально або дрібна помилка "Тлумачь")
        if (bestMatch.getScore() >= 85) {
            return new SearchResult(ResultType.SUCCESS, bestMatch.getString(), null);
        }

        // 2. Якщо схожість 60-84% (сумнівно, треба спитати "Ви мали на увазі...?")
        if (bestMatch.getScore() >= 60) {
            List<String> suggestions = results.stream()
                    .map(ExtractedResult::getString)
                    .collect(Collectors.toList());
            return new SearchResult(ResultType.SUGGESTION_NEEDED, null, suggestions);
        }

        // 3. Якщо менше 60% (якісь дурниці)
        return new SearchResult(ResultType.NOT_FOUND, null, null);
    }

    // --- Допоміжні класи для результату ---

    public record SearchResult(ResultType type, String foundName, List<String> suggestions) {}

    public enum ResultType {
        SUCCESS,            // Знайшли точно
        SUGGESTION_NEEDED,  // Знайшли схожі, треба уточнити кнопками
        NOT_FOUND           // Нічого не знайшли
    }
}