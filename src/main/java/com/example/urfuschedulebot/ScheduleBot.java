package com.example.urfuschedulebot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

@Service
public class ScheduleBot extends TelegramLongPollingBot {

    @Value("${telegram.botName}")
    private String botName;

    @Value("${telegram.token}")
    private String token;

    @Override
    public String getBotUsername() { return botName; }

    @Override
    public String getBotToken() { return token; }

    @Override
    public void onUpdateReceived(Update update) {
        if (!update.hasMessage() || !update.getMessage().hasText()) return;

        Long chatId = update.getMessage().getChatId();
        String text = update.getMessage().getText().trim();

        String reply;
        if (text.equals("/start")) {
            reply = "Привет! Я бот расписания УрФУ.\n" +
                    "Команды:\n" +
                    "/find_group РИ — поиск группы\n" +
                    "/today РИ-210001 — расписание на сегодня";
        } else if (text.startsWith("/find_group")) {
            String query = text.replace("/find_group", "").trim();
            reply = "Ищу группу: " + query + " (пока заглушка)";
        } else if (text.startsWith("/today")) {
            String group = text.replace("/today", "").trim();
            reply = "Расписание для " + group + " (пока заглушка)";
        } else {
            reply = "Не понял. Напиши /start";
        }

        sendMessage(chatId, reply);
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