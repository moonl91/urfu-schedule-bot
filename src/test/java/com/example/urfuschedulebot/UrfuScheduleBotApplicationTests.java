package com.example.urfuschedulebot;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.telegram.telegrambots.meta.generics.BotSession;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "telegram.enabled=false",
        "telegram.botName=test_bot",
        "telegram.token=test-only"
})
class UrfuScheduleBotApplicationTests {

    @Test
    void createsBotWithoutOpeningTelegramSession(ApplicationContext context) {
        assertEquals("test_bot", context.getBean(ScheduleBot.class).getBotUsername());
        assertTrue(context.getBeansOfType(BotSession.class).isEmpty());
    }

}
