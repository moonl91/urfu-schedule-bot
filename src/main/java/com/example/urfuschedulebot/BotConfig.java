package com.example.urfuschedulebot;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.telegram.telegrambots.meta.TelegramBotsApi;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.BotSession;
import org.telegram.telegrambots.updatesreceivers.DefaultBotSession;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class BotConfig {

    @Bean
    public Clock universityClock() {
        return Clock.system(ZoneId.of("Asia/Yekaterinburg"));
    }

    @Bean(destroyMethod = "stop")
    @ConditionalOnProperty(name = "telegram.enabled", havingValue = "true", matchIfMissing = true)
    public BotSession telegramSession(ScheduleBot bot) throws TelegramApiException {
        TelegramBotsApi api = new TelegramBotsApi(DefaultBotSession.class);
        return api.registerBot(bot);
    }
}
