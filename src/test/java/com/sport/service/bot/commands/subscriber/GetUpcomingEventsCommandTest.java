package com.sport.service.bot.commands.subscriber;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.sport.service.bot.TelegramMessageSender;
import com.sport.service.bot.constants.CommandsConstants;
import com.sport.service.bot.constants.ErrorConstants;
import com.sport.service.configurations.LocationProperties;
import com.sport.service.entities.Event;
import com.sport.service.mappers.event.EventMapper;
import com.sport.service.repositories.EventRepository;
import com.sport.service.services.EventService;
import com.sport.service.services.NotificationCreatorService;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.telegram.telegrambots.meta.api.objects.Message;
import org.telegram.telegrambots.meta.api.objects.User;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.stream.IntStream;

class GetUpcomingEventsCommandTest {
    // UTC is still October 31, while Moscow is already November 1, 01:00.
    private final Clock clock = Clock.fixed(Instant.parse("2026-10-31T22:00:00Z"), ZoneOffset.UTC);
    private final LocalDate today = LocalDate.of(2026, 11, 1);
    private final LocalTime now = LocalTime.of(1, 0);
    private final EventRepository repository = mock(EventRepository.class);
    private final NotificationCreatorService notifications = mock(NotificationCreatorService.class);
    private final TelegramMessageSender sender = mock(TelegramMessageSender.class);
    private final EventService service =
            new EventService(
                    repository,
                    notifications,
                    mock(ApplicationEventPublisher.class),
                    mock(EventMapper.class),
                    clock,
                    new LocationProperties("Europe/Moscow", 51.694235, 39.227656));
    private final GetUpcomingEventsCommand command =
            new GetUpcomingEventsCommand(service, notifications, sender);

    @ParameterizedTest
    @ValueSource(ints = {1, 3, 5, 6})
    void sendsAtMostFiveEventsAndMentionsAppOnlyWhenThereAreMore(int count) {
        var events =
                IntStream.range(0, count)
                        .mapToObj(
                                index ->
                                        Event.builder()
                                                .id((long) index + 1)
                                                .name("Событие " + index)
                                                .date(today.plusDays(index * 10L))
                                                .time(LocalTime.NOON)
                                                .build())
                        .toList();
        when(repository.findUpcoming(today, now, PageRequest.of(0, 6))).thenReturn(events);
        for (var event : events.subList(0, Math.min(count, 5))) {
            when(notifications.createEventNotification(event)).thenReturn(event.getName());
        }

        command.processMessage(null, message(), new String[0]);

        var order = inOrder(sender);
        for (var event : events.subList(0, Math.min(count, 5))) {
            order.verify(sender).sendMessageWithoutPhoto(10L, event.getName());
            verify(notifications).createEventNotification(event);
        }
        if (count > 5) {
            order.verify(sender)
                    .sendMessageWithoutPhoto(10L, CommandsConstants.MORE_UPCOMING_EVENTS);
        }
        verifyNoMoreInteractions(sender, notifications);
        verify(repository).findUpcoming(today, now, PageRequest.of(0, 6));
        verifyNoMoreInteractions(repository);
    }

    @Test
    void sendsEmptyMessageWhenThereAreNoUpcomingEvents() {
        command.processMessage(null, message(), new String[0]);
        verify(sender).sendMessageWithoutPhoto(10L, CommandsConstants.THERE_ARE_NO_EVENTS);
        verifyNoMoreInteractions(sender);
        verifyNoInteractions(notifications);
    }

    @Test
    void reportsQueryFailureWithoutClaimingThatNoEventsExist() {
        when(repository.findUpcoming(today, now, PageRequest.of(0, 6)))
                .thenThrow(new IllegalStateException("Database unavailable"));
        command.processMessage(null, message(), new String[0]);
        verify(sender).sendMessageWithoutPhoto(10L, ErrorConstants.ERROR_HAPPENED);
        verifyNoMoreInteractions(sender);
        verifyNoInteractions(notifications);
    }

    private static Message message() {
        var user = new User();
        user.setId(10L);
        var message = new Message();
        message.setFrom(user);
        return message;
    }
}
