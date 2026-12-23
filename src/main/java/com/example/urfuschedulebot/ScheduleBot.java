package com.example.urfuschedulebot;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.ArrayList;
import java.util.List;

@Service
public class ScheduleBot extends TelegramLongPollingBot {
    private static final Logger log = LoggerFactory.getLogger(ScheduleBot.class);
    private static final int MESSAGE_LIMIT = 4096;

    private final String botName;
    private final ScheduleCommands commands;
    private final GroupMenu menu;

    ScheduleBot(String botName, String token, ScheduleCommands commands) {
        this(botName, token, commands, null);
    }

    @Autowired
    public ScheduleBot(@Value("${telegram.botName}") String botName,
                       @Value("${telegram.token}") String token,
                       ScheduleCommands commands, GroupMenu menu) {
        super(token);
        this.botName = botName;
        this.commands = commands;
        this.menu = menu;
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
        MenuPage reply;
        if (!message.hasText()) {
            reply = MenuPage.plain("Я понимаю текстовые команды. Напиши /help.");
        } else if (message.isUserMessage() && menu != null) {
            reply = menu.reply(message.getChatId(), message.getText(), botName);
        } else {
            reply = MenuPage.plain(commands.answer(message.getText(), botName));
        }
        if (!reply.text().isBlank()) {
            sendMessage(message.getChatId(), reply);
        }
    }

    private ReplyKeyboardMarkup keyboard(MenuPage reply) {
        List<KeyboardRow> rows = new ArrayList<>();
        for (var labels : reply.rows()) {
            KeyboardRow row = new KeyboardRow();
            labels.forEach(row::add);
            rows.add(row);
        }
        ReplyKeyboardMarkup markup = new ReplyKeyboardMarkup();
        markup.setKeyboard(rows);
        markup.setResizeKeyboard(true);
        return markup;
    }

    private void sendMessage(Long chatId, MenuPage reply) {
        var parts = splitMessage(reply.text().stripTrailing());
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            if (part.isBlank()) {
                continue;
            }
            SendMessage msg = new SendMessage(chatId.toString(), part);
            if (i == parts.size() - 1 && !reply.rows().isEmpty()) {
                msg.setReplyMarkup(keyboard(reply));
            }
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
