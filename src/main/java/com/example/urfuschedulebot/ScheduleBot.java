package com.example.urfuschedulebot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.ArrayList;
import java.util.List;

@Service
public class ScheduleBot extends TelegramLongPollingBot {
    private static final Logger log = LoggerFactory.getLogger(ScheduleBot.class);
    private static final int MESSAGE_LIMIT = 4096;

    private final String botName;
    private final ScheduleCommands commands;

    public ScheduleBot(@Value("${telegram.botName}") String botName,
                       @Value("${telegram.token}") String token,
                       ScheduleCommands commands) {
        super(token);
        this.botName = botName;
        this.commands = commands;
    }

    @Override
    public String getBotUsername() {
        return botName;
    }

    @Override
    public void onUpdateReceived(Update update) {
        if (!update.hasMessage()) {
            return;
        }

        var message = update.getMessage();
        if (!message.isUserMessage() && (!message.hasText() || !message.getText().startsWith("/"))) {
            return;
        }
        String reply = message.hasText()
                ? commands.answer(message.getText(), botName)
                : "Я понимаю текстовые команды. Напиши /help.";
        if (!reply.isBlank()) {
            sendMessage(message.getChatId(), reply);
        }
    }

    private void sendMessage(Long chatId, String text) {
        for (String part : splitMessage(text)) {
            if (part.isBlank()) {
                continue;
            }
            SendMessage msg = new SendMessage(chatId.toString(), part);
            try {
                execute(msg);
            } catch (TelegramApiException e) {
                log.warn("Telegram не принял сообщение ({})", e.getClass().getSimpleName());
                return;
            }
        }
    }

    static List<String> splitMessage(String text) {
        List<String> parts = new ArrayList<>();
        int start = 0;
        while (text.length() - start > MESSAGE_LIMIT) {
            int end = start + MESSAGE_LIMIT;
            int lineBreak = text.lastIndexOf('\n', end - 1);
            if (lineBreak >= start) {
                end = lineBreak + 1;
            } else if (Character.isHighSurrogate(text.charAt(end - 1))) {
                end--;
            }
            parts.add(text.substring(start, end));
            start = end;
        }
        parts.add(text.substring(start));
        return parts;
    }
}
