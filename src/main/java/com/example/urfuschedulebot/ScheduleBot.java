package com.example.urfuschedulebot;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

@Service
public class ScheduleBot extends TelegramLongPollingBot {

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
        SendMessage msg = new SendMessage();
        msg.setChatId(chatId.toString());
        msg.setText(text);
        try {
            execute(msg);
        } catch (TelegramApiException e) {
            e.printStackTrace();
        }
    }
}
