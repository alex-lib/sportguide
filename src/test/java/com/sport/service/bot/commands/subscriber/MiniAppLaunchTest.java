package com.sport.service.bot.commands.subscriber;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.sport.service.bot.SportGuideBot;
import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.bot.constants.MenuConstants;
import com.sport.service.dto.JointTrainingRejectingDto;
import com.sport.service.entities.Subscriber;
import com.sport.service.entities.enums.subscriber.RoleType;
import com.sport.service.repositories.PlaceRepository;
import com.sport.service.repositories.SubscriberRepository;
import com.sport.service.services.CatalogSubmissionService;
import com.sport.service.services.JointTrainingService;
import com.sport.service.services.NotificationCreatorService;
import com.sport.service.services.NotificationSenderService;
import com.sport.service.services.SubscriberService;
import com.sport.service.store.commands.CommandStateStore;
import com.sport.service.store.commands.sessions.JointTrainingRejectingSession;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Chat;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.objects.User;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.ReplyKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.KeyboardButton;

import java.util.List;
import java.util.Optional;

class MiniAppLaunchTest {
    private static final String APP_URL = "https://example.org/sportguide/";
    private final ApplicationContext context = mock(ApplicationContext.class);
    private final SportGuideBot bot = mock(SportGuideBot.class);
    private final TelegramMessageSender sender = new TelegramMessageSender(context);
    private final SubscriberRepository repository = mock(SubscriberRepository.class);
    private final NotificationSenderService alerts = mock(NotificationSenderService.class);
    private final NotificationCreatorService creator = mock(NotificationCreatorService.class);
    private final PlaceRepository places = mock(PlaceRepository.class);
    private final SubscriberService subscribers = new SubscriberService(repository, sender, alerts, creator, places);
    private final Message message = new Message();

    @BeforeEach
    void setup() {
        when(context.getBean(SportGuideBot.class)).thenReturn(bot);
        when(places.count()).thenReturn(231L);
        ReflectionTestUtils.setField(sender, "webappUrl", APP_URL);
        ReflectionTestUtils.setField(subscribers, "adminId", "20");
        message.setFrom(new User(10L, "Спорт", false));
        message.setChat(new Chat(10L, "private"));
    }

    @Test
    void trainingLinkStartsTheExistingAiCommandInPrivateChat() {
        existingUser(RoleType.SUBSCRIBER);
        message.setText("/start training");
        var training = mock(CreateTrainingProgramCommand.class);
        var start = new StartCommand(subscribers, sender, training);
        var router = new SportGuideBot("token", "test_bot", List.of(start), mock(CommandStateStore.class),
                mock(JointTrainingService.class), mock(JointTrainingRejectingSession.class), sender, creator,
                mock(CatalogSubmissionService.class));
        Update update = new Update();
        update.setMessage(message);
        router.processNonCommandUpdate(update);
        verify(training).processMessage(eq(router), eq(message), any(String[].class));
        verifyNoInteractions(alerts);
    }

    @Test
    void firstStartRegistersOnceAndOffersMiniAppAndStickers() throws Exception {
        new StartCommand(subscribers, sender, mock(CreateTrainingProgramCommand.class)).processMessage(bot, message, new String[0]);

        assertNewSubscriberNotifications();
        verify(alerts).sendAdminAlertNotification(any(), eq(20L));
        assertStartMessages(RoleType.SUBSCRIBER);
    }

    @ParameterizedTest
    @EnumSource(RoleType.class)
    void repeatedStartShowsBothButtonsWithoutNewRegistrationAlert(RoleType role) throws Exception {
        existingUser(role);
        new StartCommand(subscribers, sender, mock(CreateTrainingProgramCommand.class)).processMessage(bot, message, new String[0]);

        assertStartMessages(role);
        verifyNoInteractions(alerts);
    }

    @Test
    void greetingRefreshesPlaceCountOnEachStart() throws Exception {
        existingUser(RoleType.SUBSCRIBER);
        when(places.count()).thenReturn(99L, 100L);
        StartCommand start = new StartCommand(subscribers, sender, mock(CreateTrainingProgramCommand.class));
        start.processMessage(bot, message, new String[0]);
        start.processMessage(bot, message, new String[0]);

        List<SendMessage> messages = sentMessages(4);
        assertLaunch(messages.get(1), CommandsConstants.GREETING_MESSAGE.formatted(99L));
        assertLaunch(messages.get(3), CommandsConstants.GREETING_MESSAGE.formatted(100L));
    }

    @Test
    void registrationOutsideStartAlsoUsesCurrentPlaceCount() throws Exception {
        subscribers.addSubscriber(message.getFrom());
        assertNewSubscriberNotifications();
        assertLaunch(sentMessages(1).getFirst(), CommandsConstants.GREETING_MESSAGE.formatted(231L));
    }

    @Test
    void repeatedStartPreservesNotificationChoices() {
        Subscriber existing = Subscriber.builder()
                .id(10L).role(RoleType.SUBSCRIBER)
                .getEvents(false).getWeather(true).getPlaces(false).getCoaches(true).getJointTrainings(false)
                .build();
        when(repository.findById(10L)).thenReturn(Optional.of(existing));

        new StartCommand(subscribers, sender, mock(CreateTrainingProgramCommand.class)).processMessage(bot, message, new String[0]);

        verify(repository).save(existing);
        assertFalse(existing.getGetEvents());
        assertTrue(existing.getGetWeather());
        assertFalse(existing.getGetPlaces());
        assertTrue(existing.getGetCoaches());
        assertFalse(existing.getGetJointTrainings());
    }

    private void assertNewSubscriberNotifications() {
        var saved = ArgumentCaptor.forClass(Subscriber.class);
        verify(repository).save(saved.capture());
        Subscriber user = saved.getValue();
        assertTrue(user.getGetEvents());
        assertTrue(user.getGetWeather());
        assertTrue(user.getGetPlaces());
        assertTrue(user.getGetCoaches());
        assertTrue(user.getGetJointTrainings());
    }

    @ParameterizedTest
    @EnumSource(RoleType.class)
    void menuRestoresKeyboardForCurrentRole(RoleType role) throws Exception {
        existingUser(role);
        new MenuCommand(subscribers, sender).processMessage(bot, message, new String[0]);

        assertMenu(sentMessages(1).getFirst(), role);
        verifyNoInteractions(places);
    }

    @ParameterizedTest
    @ValueSource(strings = {"🚀 Открыть SportGuide", "/app"})
    void keyboardAndAppCommandOpenTheSameMiniAppDuringPendingModeration(String text) throws Exception {
        JointTrainingRejectingSession session = mock(JointTrainingRejectingSession.class);
        JointTrainingService trainings = mock(JointTrainingService.class);
        when(session.isWaiting(20L)).thenReturn(true);
        when(session.get(20L)).thenReturn(new JointTrainingRejectingDto(20L, 3L, 0L));
        SportGuideBot router = new SportGuideBot("token", "test_bot", List.of(new AppCommand(sender)),
                mock(CommandStateStore.class), trainings, session, sender, creator, mock(CatalogSubmissionService.class));
        ReflectionTestUtils.setField(router, "secondAdminId", "20");
        Update update = new Update();
        message.setText(text);
        update.setMessage(message);
        router.processNonCommandUpdate(update);

        assertLaunch(sentMessages(1).getFirst(), CommandsConstants.APP_MESSAGE);
        verifyNoInteractions(trainings);
        message.setText("Сообщение другого пользователя");
        router.processNonCommandUpdate(update);
        verifyNoInteractions(trainings);
        message.setFrom(new User(20L, "Админ", false));
        message.setChat(new Chat(20L, "private"));
        when(creator.createJointTrainingRejectionConfirmation(3L, "Причина отказа")).thenReturn("Отклонено");
        message.setText("Причина отказа");
        router.processNonCommandUpdate(update);
        verify(trainings).rejectJointTraining(3L, "Причина отказа");
        verify(session).clear(20L);
    }

    @Test
    void groupCommandsDoNotSendPrivateLaunchMessages() throws Exception {
        message.setChat(new Chat(-10L, "group"));
        existingUser(RoleType.SUBSCRIBER);
        new StartCommand(subscribers, sender, mock(CreateTrainingProgramCommand.class)).processMessage(bot, message, new String[0]);
        new AppCommand(sender).processMessage(bot, message, new String[0]);

        assertEquals("-10", sentMessages(1).getFirst().getChatId());
    }

    private void existingUser(RoleType role) {
        when(repository.findById(10L)).thenReturn(Optional.of(Subscriber.builder().id(10L).role(role).build()));
    }

    private List<SendMessage> sentMessages(int count) throws Exception {
        var requests = ArgumentCaptor.forClass(SendMessage.class);
        verify(bot, times(count)).execute(requests.capture());
        for (SendMessage request : requests.getAllValues()) {
            request.validate();
        }
        return requests.getAllValues();
    }

    private void assertStartMessages(RoleType role) throws Exception {
        List<SendMessage> messages = sentMessages(2);
        assertMenu(messages.getFirst(), role);
        String hint = messages.getFirst().getText();
        assertTrue(hint.contains("/menu"));
        assertFalse(hint.contains("Доступные команды"));
        assertEquals(role == RoleType.ADMIN, hint.contains("Меню администратора"));
        assertLaunch(messages.getLast(), CommandsConstants.GREETING_MESSAGE.formatted(231L));
        assertTrue(messages.getLast().getText().contains("Спортивных мест в каталоге — <b>231</b>"));
        assertTrue(messages.getLast().getText().contains("нажми «+»"));
        assertTrue(messages.getLast().getText().contains("По вопросам сотрудничества"));
        verify(places).count();
    }

    private void assertMenu(SendMessage request, RoleType role) {
        ReplyKeyboardMarkup menu = assertInstanceOf(ReplyKeyboardMarkup.class, request.getReplyMarkup());
        assertFalse(menu.getIsPersistent());
        assertTrue(menu.getOneTimeKeyboard());
        var firstRow = menu.getKeyboard().getFirst();
        assertEquals(1, firstRow.size());
        assertEquals("🚀 Открыть SportGuide", firstRow.getFirst().getText());
        assertNull(firstRow.getFirst().getWebApp());
        var labels = menu.getKeyboard().stream().flatMap(List::stream).map(KeyboardButton::getText).toList();
        assertTrue(labels.containsAll(List.of(MenuConstants.CHOOSE_PLACE, MenuConstants.UPCOMING_EVENTS,
                MenuConstants.SUBSCRIBE_TO_NOTIFICATIONS, MenuConstants.UNSUBSCRIBE_TO_NOTIFICATIONS,
                MenuConstants.CREATE_TRAINING_PROGRAM)));
        for (String command : List.of(MenuConstants.CREATE_PLACE, MenuConstants.DELETE_PLACE,
                MenuConstants.CREATE_COACH, MenuConstants.DELETE_COACH, MenuConstants.CREATE_EVENT,
                MenuConstants.DELETE_EVENT, MenuConstants.CREATE_EVENT_FROM_TEXT, MenuConstants.SEND_MESSAGE_TO_ALL_USERS)) {
            assertEquals(role == RoleType.ADMIN, labels.contains(command), command);
        }
        assertEquals(role == RoleType.SUBSCRIBER, labels.contains(MenuConstants.CONTACT_ADMIN));
    }

    private void assertLaunch(SendMessage request, String text) {
        assertEquals("10", request.getChatId());
        assertEquals("HTML", request.getParseMode());
        assertEquals(text, request.getText());
        InlineKeyboardMarkup inline = assertInstanceOf(InlineKeyboardMarkup.class, request.getReplyMarkup());
        var rows = inline.getKeyboard();
        assertEquals(2, rows.size());
        assertEquals(1, rows.getFirst().size());
        assertEquals(1, rows.getLast().size());
        var button = rows.getFirst().getFirst();
        assertEquals("🚀 Открыть SportGuide", button.getText());
        assertEquals(APP_URL, button.getWebApp().getUrl());
        assertNull(button.getUrl());
        assertNull(button.getCallbackData());

        var stickers = rows.getLast().getFirst();
        assertEquals("🎁 Забрать стикеры", stickers.getText());
        assertEquals("https://t.me/addstickers/SportGuide", stickers.getUrl());
        assertNull(stickers.getWebApp());
        assertNull(stickers.getCallbackData());
    }
}
