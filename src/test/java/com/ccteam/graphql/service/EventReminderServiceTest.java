/*
 * Copyright (c) 2026 by Yann39
 *
 * This file is part of CCTeam GraphQL application.
 *
 * CCTeam GraphQL is free software: you can redistribute it
 * and/or modify it under the terms of the GNU General Public License
 * as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * CCTeam GraphQL is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with CCTeam GraphQL. If not, see <http://www.gnu.org/licenses/>.
 *
 */

package com.ccteam.graphql.service;

import com.ccteam.graphql.config.DateTimeUtils;
import com.ccteam.graphql.entities.Circuit;
import com.ccteam.graphql.entities.Event;
import com.ccteam.graphql.entities.EventReminder;
import com.ccteam.graphql.entities.Track;
import com.ccteam.graphql.enums.ReminderOffset;
import com.ccteam.graphql.repository.EventReminderRepository;
import com.ccteam.graphql.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventReminderServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 7, 12, 10, 0);

    @Mock
    private EventRepository eventRepository;
    @Mock
    private EventReminderRepository eventReminderRepository;
    @Mock
    private PushNotificationService pushNotificationService;
    @InjectMocks
    private EventReminderService service;

    private final Event event = new Event();

    @BeforeEach
    void setUp() {
        event.setId(74L);
        event.setTitle("Track day");
        event.setStartDate(LocalDateTime.of(2026, 7, 13, 8, 0));
        lenient().when(pushNotificationService.isEnabled()).thenReturn(true);
    }

    @Test
    void should_look_for_the_events_of_every_offset_in_club_time() {
        run();

        for (final ReminderOffset offset : ReminderOffset.values()) {
            verify(eventRepository).findEventsStartingBetween(NOW, NOW.plus(offset.getDuration()));
        }
    }

    @Test
    void should_send_and_stamp_the_reminder() {
        final Circuit circuit = new Circuit();
        circuit.setName("Bresse");
        final Track track = new Track();
        track.setCircuit(circuit);
        event.setTrack(track);
        startsWithinOneDay();
        when(pushNotificationService.sendToTopic(any(), any(), any(), any())).thenReturn(true);

        run();

        verify(pushNotificationService).sendToTopic("event-74-1d", "Rappel : Track day",
                "C'est bientôt ! Rendez-vous le 13.07.2026 à 08:00 sur le circuit Bresse.",
                Map.of("type", "event", "id", "74"));
        final ArgumentCaptor<EventReminder> captor = ArgumentCaptor.forClass(EventReminder.class);
        verify(eventReminderRepository).save(captor.capture());
        assertThat(captor.getValue().getEventId()).isEqualTo(74L);
        assertThat(captor.getValue().getOffsetKey()).isEqualTo("1d");
    }

    @Test
    void should_leave_the_circuit_out_when_unknown() {
        startsWithinOneDay();

        run();

        verify(pushNotificationService).sendToTopic("event-74-1d", "Rappel : Track day",
                "C'est bientôt ! Rendez-vous le 13.07.2026 à 08:00.", Map.of("type", "event", "id", "74"));
    }

    @Test
    void should_not_stamp_a_failed_reminder_so_it_is_retried() {
        startsWithinOneDay();
        when(pushNotificationService.sendToTopic(any(), any(), any(), any())).thenReturn(false);

        run();

        verify(eventReminderRepository, never()).save(any());
    }

    @Test
    void should_not_send_the_same_reminder_twice() {
        startsWithinOneDay();
        when(eventReminderRepository.existsByEventIdAndOffsetKey(74L, "1d")).thenReturn(true);

        run();

        verify(pushNotificationService, never()).sendToTopic(any(), any(), any(), any());
    }

    @Test
    void should_do_nothing_when_notifications_are_disabled() {
        when(pushNotificationService.isEnabled()).thenReturn(false);

        run();

        verifyNoInteractions(eventRepository, eventReminderRepository);
    }

    private void startsWithinOneDay() {
        // the default answer is an empty list for the other offsets
        lenient().when(eventRepository.findEventsStartingBetween(NOW, NOW.plusDays(1))).thenReturn(List.of(event));
    }

    private void run() {
        try (MockedStatic<DateTimeUtils> clock = mockStatic(DateTimeUtils.class, CALLS_REAL_METHODS)) {
            clock.when(DateTimeUtils::nowParis).thenReturn(NOW);
            service.sendUpcomingEventReminders();
        }
    }

}
