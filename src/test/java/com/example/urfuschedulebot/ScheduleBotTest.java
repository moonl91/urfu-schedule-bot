package com.example.urfuschedulebot;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Chat;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ScheduleBotTest {
    private final ScheduleCommands commands = mock(ScheduleCommands.class);
    private final ScheduleBot bot = spy(new ScheduleBot("test_bot", "test-only", commands));

    @BeforeEach
    void disableTelegram() throws TelegramApiException {
        doReturn(new Message()).when(bot).execute(any(SendMessage.class));
    }

    @Test
    void sendsAnswerToOriginalChat() throws TelegramApiException {
        when(commands.answer("/start", "test_bot")).thenReturn("Привет!");
        bot.onUpdateReceived(update("private", "/start"));

        var sent = ArgumentCaptor.forClass(SendMessage.class);
        verify(bot).execute(sent.capture());
        assertEquals("123", sent.getValue().getChatId());
        assertEquals("Привет!", sent.getValue().getText());
    }

    @Test
    void suggestsHelpForNonTextPrivateMessage() throws TelegramApiException {
        bot.onUpdateReceived(update("private", null));
        verify(bot).execute(argThat((SendMessage message) -> message.getText().contains("/help")));
        verifyNoInteractions(commands);
    }

    @Test
    void ignoresUnrelatedUpdatesAndGroupConversation() throws TelegramApiException {
        bot.onUpdateReceived(new Update());
        bot.onUpdateReceived(update("group", "Привет всем!"));
        verifyNoInteractions(commands);
        verify(bot, never()).execute(any(SendMessage.class));
    }

    @Test
    void stopsSendingAfterTelegramException() throws TelegramApiException {
        when(commands.answer("/week", "test_bot")).thenReturn("я".repeat(5000));
        doThrow(new TelegramApiException("test")).when(bot).execute(any(SendMessage.class));
        assertDoesNotThrow(() -> bot.onUpdateReceived(update("private", "/week")));
        verify(bot, times(1)).execute(any(SendMessage.class));
    }

    @Test
    void keepsLinesAndUnicodeCharactersIntact() {
        String first = "Понедельник\n";
        String text = first + "а".repeat(4095) + "📚" + "я".repeat(5000);
        var parts = ScheduleBot.splitMessage(text);
        assertEquals(first, parts.get(0));
        assertEquals(text, String.join("", parts));
        for (String part : parts) {
            assertTrue(part.length() <= 4096);
            assertFalse(Character.isHighSurrogate(part.charAt(part.length() - 1)));
        }
    }

    @Test
    void sendsKeyboardOnlyWithLastPartInPrivateChat() throws TelegramApiException {
        var menu = mock(GroupMenu.class);
        var withMenu = spy(new ScheduleBot("test_bot", "test-only", commands, menu));
        doReturn(new Message()).when(withMenu).execute(any(SendMessage.class));
        when(menu.reply(123L, "Сегодня", "test_bot"))
                .thenReturn(MenuPage.home("я".repeat(4500), "РИ-250901"));
        withMenu.onUpdateReceived(update("private", "Сегодня"));

        var sent = ArgumentCaptor.forClass(SendMessage.class);
        verify(withMenu, times(2)).execute(sent.capture());
        assertNull(sent.getAllValues().get(0).getReplyMarkup());
        var keyboard = assertInstanceOf(ReplyKeyboardMarkup.class, sent.getValue().getReplyMarkup());
        assertTrue(keyboard.getResizeKeyboard());
        assertEquals(List.of("Сегодня", "Завтра"), keyboard.getKeyboard().get(0).stream()
                .map(button -> button.getText()).toList());
        verifyNoInteractions(commands);
    }

    @Test
    void groupChatDoesNotUsePersonalPreferencesOrKeyboard() throws TelegramApiException {
        var menu = mock(GroupMenu.class);
        var withMenu = spy(new ScheduleBot("test_bot", "test-only", commands, menu));
        doReturn(new Message()).when(withMenu).execute(any(SendMessage.class));
        when(commands.answer("/today", "test_bot")).thenReturn("Укажи название группы");
        withMenu.onUpdateReceived(update("group", "Сегодня"));
        withMenu.onUpdateReceived(update("group", "/today"));
        var sent = ArgumentCaptor.forClass(SendMessage.class);
        verify(withMenu).execute(sent.capture());
        assertEquals("Укажи название группы", sent.getValue().getText());
        assertNull(sent.getValue().getReplyMarkup());
        verifyNoInteractions(menu);
    }

    private Update update(String chatType, String text) {
        Chat chat = new Chat();
        chat.setId(123L);
        chat.setType(chatType);
        Message message = new Message();
        message.setChat(chat);
        message.setText(text);
        Update update = new Update();
        update.setMessage(message);
        return update;
    }
}
