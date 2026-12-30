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

import com.ccteam.graphql.entities.Bike;
import com.ccteam.graphql.entities.Event;
import com.ccteam.graphql.entities.EventMember;
import com.ccteam.graphql.entities.EventSession;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.entities.Organizer;
import com.ccteam.graphql.entities.Track;
import com.ccteam.graphql.model.EventSessionGroupInput;
import com.ccteam.graphql.repository.BikeRepository;
import com.ccteam.graphql.repository.EventReminderRepository;
import com.ccteam.graphql.repository.EventRepository;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.repository.OrganizerRepository;
import com.ccteam.graphql.repository.TrackRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static com.ccteam.graphql.TestFixtures.authentication;
import static com.ccteam.graphql.TestFixtures.bike;
import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    private static final long EVENT_ID = 74L;
    private static final long JANE_ID = 1L;
    private static final long JOHN_ID = 2L;
    private static final Authentication JANE = authentication("jane@example.com", Member.Role.ROLE_MEMBER);
    private static final Authentication JOHN = authentication("john@example.com", Member.Role.ROLE_MEMBER);
    private static final Authentication ADMIN = authentication("admin@example.com", Member.Role.ROLE_ADMIN);
    private static final String START = "2026-07-13T08:00:00";
    private static final String END = "2026-07-13T17:00:00";

    @Mock
    private EventRepository eventRepository;
    @Mock
    private TrackRepository trackRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private BikeRepository bikeRepository;
    @Mock
    private OrganizerRepository organizerRepository;
    @Mock
    private EventReminderRepository eventReminderRepository;
    @InjectMocks
    private EventService service;

    private final Member jane = member(JANE_ID, "jane@example.com");
    private final Member john = member(JOHN_ID, "john@example.com");
    private final Event event = new Event();

    @BeforeEach
    void setUp() {
        event.setId(EVENT_ID);
        event.setStartDate(LocalDateTime.parse(START));
        event.setParticipants(new HashSet<>());
        lenient().when(eventRepository.findByIdCustom(EVENT_ID)).thenReturn(Optional.of(event));
        lenient().when(eventRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(memberRepository.findByIdCustom(JANE_ID)).thenReturn(Optional.of(jane));
        lenient().when(memberRepository.findById(JANE_ID)).thenReturn(Optional.of(jane));
        lenient().when(trackRepository.findByIdCustom(3L)).thenReturn(Optional.of(new Track()));
        lenient().when(organizerRepository.findById(4L)).thenReturn(Optional.of(new Organizer()));
    }

    // ---- creation, update, deletion ----

    @Test
    void should_create_an_event() {
        final Event created = service.createEvent("Track day", "Desc", START, END, 3L, 4L, BigDecimal.TEN, JANE_ID);

        assertThat(created.getTitle()).isEqualTo("Track day");
        // the dates are club dates, stored as entered
        assertThat(created.getStartDate()).isEqualTo(START);
        assertThat(created.getEndDate()).isEqualTo(END);
        assertThat(created.getCreatedBy()).isSameAs(jane);
    }

    @ParameterizedTest
    @CsvSource({"404, 4, 1, track_not_found", "3, 404, 1, organizer_not_found", "3, 4, 404, member_not_found"})
    void should_refuse_unknown_references(long trackId, long organizerId, long memberId, String code) {
        assertErrorCode(code, () -> service.createEvent("T", "D", START, END, trackId, organizerId, null, memberId));
        assertErrorCode(code,
                () -> service.updateEvent(EVENT_ID, "T", "D", START, END, trackId, organizerId, null, memberId));
        verify(eventRepository, never()).save(any());
    }

    @Test
    void rescheduling_an_event_resets_its_reminders() {
        service.updateEvent(EVENT_ID, "T", "D", "2026-07-14T08:00:00", END, 3L, 4L, null, JANE_ID);

        verify(eventReminderRepository).deleteByEventId(EVENT_ID);
        assertThat(event.getStartDate()).isEqualTo("2026-07-14T08:00:00");
        assertThat(event.getModifiedBy()).isSameAs(jane);
    }

    @Test
    void updating_an_event_without_rescheduling_keeps_its_reminders() {
        service.updateEvent(EVENT_ID, "New title", "D", START, END, 3L, 4L, null, JANE_ID);

        verify(eventReminderRepository, never()).deleteByEventId(anyLong());
        assertThat(event.getTitle()).isEqualTo("New title");
    }

    @Test
    void should_delete_an_event_with_its_reminders() {
        assertThat(service.deleteEvent(EVENT_ID)).isSameAs(event);

        verify(eventReminderRepository).deleteByEventId(EVENT_ID);
        verify(eventRepository).delete(event);
    }

    @Test
    void should_refuse_an_unknown_event() {
        assertErrorCode("event_not_found", () -> service.getEventById(404L));
        assertErrorCode("event_not_found",
                () -> service.updateEvent(404L, "T", "D", START, END, 3L, 4L, null, JANE_ID));
        assertErrorCode("event_not_found", () -> service.deleteEvent(404L));
        assertErrorCode("event_not_found", () -> service.registerToEvent(404L, JANE_ID, null, JANE));
        assertErrorCode("event_not_found", () -> service.unregisterFromEvent(404L, JANE_ID, JANE));
        assertErrorCode("event_not_found", () -> service.setEventMemberBike(404L, JANE_ID, null));
        assertErrorCode("event_not_found", () -> service.setEventSessions(404L, List.of()));
        assertErrorCode("event_not_found", () -> service.setEventMemberSessions(404L, JANE_ID, List.of()));
        assertErrorCode("event_not_found", () -> service.setEventMemberComment(404L, JANE_ID, null));
    }

    // ---- registration ----

    @Test
    void should_register_a_member_with_their_bike() {
        final Bike bike = bike(10L, jane);
        when(bikeRepository.findById(10L)).thenReturn(Optional.of(bike));

        service.registerToEvent(EVENT_ID, JANE_ID, 10L, JANE);

        assertThat(event.getParticipants()).singleElement().satisfies(participation -> {
            assertThat(participation.getMember()).isSameAs(jane);
            assertThat(participation.getEvent()).isSameAs(event);
            assertThat(participation.getBike()).isSameAs(bike);
        });
    }

    @Test
    void should_register_a_member_without_bike() {
        service.registerToEvent(EVENT_ID, JANE_ID, null, JANE);

        assertThat(event.getParticipants()).singleElement().extracting(EventMember::getBike).isNull();
    }

    @Test
    void should_refuse_to_register_twice() {
        participation(100L, jane);

        assertErrorCode("member_already_registered_to_event", () -> service.registerToEvent(EVENT_ID, JANE_ID, null, JANE));
    }

    @Test
    void should_refuse_the_bike_of_another_member() {
        when(bikeRepository.findById(10L)).thenReturn(Optional.of(bike(10L, john)));

        assertErrorCode("bike_not_owned", () -> service.registerToEvent(EVENT_ID, JANE_ID, 10L, JANE));
        assertErrorCode("bike_not_found", () -> service.registerToEvent(EVENT_ID, JANE_ID, 404L, JANE));
        participation(100L, jane);
        assertErrorCode("bike_not_owned", () -> service.setEventMemberBike(EVENT_ID, JANE_ID, 10L));
        verify(eventRepository, never()).save(any());
    }

    @Test
    void should_change_and_clear_the_bike_of_a_participation() {
        final EventMember participation = participation(100L, jane);
        final Bike bike = bike(10L, jane);
        when(bikeRepository.findById(10L)).thenReturn(Optional.of(bike));

        service.setEventMemberBike(EVENT_ID, JANE_ID, 10L);
        assertThat(participation.getBike()).isSameAs(bike);

        service.setEventMemberBike(EVENT_ID, JANE_ID, null);
        assertThat(participation.getBike()).isNull();
    }

    @Test
    void should_unregister_only_the_given_member() {
        participation(100L, jane);
        final EventMember johnParticipation = participation(101L, john);

        service.unregisterFromEvent(EVENT_ID, JANE_ID, JANE);

        assertThat(event.getParticipants()).containsExactly(johnParticipation);
    }

    @Test
    void a_member_cannot_register_or_unregister_another_member() {
        assertErrorCode("forbidden", () -> service.registerToEvent(EVENT_ID, JANE_ID, null, JOHN));
        assertThat(event.getParticipants()).isEmpty();

        final EventMember participation = participation(100L, jane);
        assertErrorCode("forbidden", () -> service.unregisterFromEvent(EVENT_ID, JANE_ID, JOHN));
        assertThat(event.getParticipants()).containsExactly(participation);
        verify(eventRepository, never()).save(any());
    }

    @Test
    void an_admin_can_register_and_unregister_any_member() {
        service.registerToEvent(EVENT_ID, JANE_ID, null, ADMIN);
        assertThat(event.getParticipants()).singleElement().extracting(EventMember::getMember).isSameAs(jane);

        service.unregisterFromEvent(EVENT_ID, JANE_ID, ADMIN);
        assertThat(event.getParticipants()).isEmpty();
    }

    @Test
    void should_refuse_a_member_who_is_not_registered() {
        participation(101L, john);
        final String code = "member_not_registered_to_event";

        assertErrorCode(code, () -> service.unregisterFromEvent(EVENT_ID, JANE_ID, JANE));
        assertErrorCode(code, () -> service.setEventMemberBike(EVENT_ID, JANE_ID, null));
        assertErrorCode(code, () -> service.setEventMemberSessions(EVENT_ID, JANE_ID, List.of()));
        assertErrorCode(code, () -> service.setEventMemberComment(EVENT_ID, JANE_ID, "Hi"));
    }

    // ---- session schedule ----

    @Test
    void should_expand_the_session_groups() {
        service.setEventSessions(EVENT_ID, List.of(group(2, 20), group(1, 25)));

        assertThat(event.getSessions()).extracting(EventSession::getPosition).containsExactly(1, 2, 3);
        assertThat(event.getSessions()).extracting(EventSession::getDurationMinutes).containsExactly(20, 20, 25);
    }

    @Test
    void an_empty_schedule_removes_the_sessions() {
        session(1L, 1);

        service.setEventSessions(EVENT_ID, null);

        assertThat(event.getSessions()).isEmpty();
    }

    @Test
    void rebuilding_the_schedule_keeps_the_skipped_sessions_by_rank() {
        session(1L, 1);
        final EventSession second = session(2L, 2);
        final EventSession third = session(3L, 3);
        final EventMember janeParticipation = participation(100L, jane);
        janeParticipation.getSkippedSessions().addAll(List.of(second, third));
        final EventMember johnParticipation = participation(101L, john);

        // the third session does not exist anymore
        service.setEventSessions(EVENT_ID, List.of(group(2, 25)));

        assertThat(janeParticipation.getSkippedSessions()).containsExactly(event.getSessions().last());
        assertThat(janeParticipation.getSkippedSessions()).doesNotContain(second);
        assertThat(johnParticipation.getSkippedSessions()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"0, 20", "-1, 20", "5, 0", "5, 601", "-, 20", "5, -"})
    void should_refuse_an_invalid_session_group(Integer count, Integer minutes) {
        final List<EventSessionGroupInput> groups = List.of(group(1, 20), group(count, minutes));

        assertErrorCode("invalid_session_group", () -> service.setEventSessions(EVENT_ID, groups));
    }

    @Test
    void should_refuse_a_null_session_group() {
        final List<EventSessionGroupInput> groups = Arrays.asList(group(1, 20), null);

        assertErrorCode("invalid_session_group", () -> service.setEventSessions(EVENT_ID, groups));
    }

    @Test
    void should_limit_the_number_of_sessions_over_all_the_groups() {
        final List<EventSessionGroupInput> tooMany = List.of(group(25, 20), group(26, 20));
        final EventSession existing = session(1L, 1);

        assertErrorCode("too_many_sessions", () -> service.setEventSessions(EVENT_ID, tooMany));
        assertThat(event.getSessions()).containsExactly(existing);

        service.setEventSessions(EVENT_ID, List.of(group(25, 20), group(25, 600)));
        assertThat(event.getSessions()).hasSize(50);
    }

    @Test
    void should_limit_the_number_of_sessions_even_when_the_total_overflows_an_int() {
        final List<EventSessionGroupInput> overflowing =
                List.of(group(Integer.MAX_VALUE, 20), group(Integer.MAX_VALUE, 20));

        assertErrorCode("too_many_sessions", () -> service.setEventSessions(EVENT_ID, overflowing));
    }

    // ---- participation details ----

    @Test
    void should_replace_the_skipped_sessions() {
        final EventSession first = session(1L, 1);
        final EventSession second = session(2L, 2);
        final EventMember participation = participation(100L, jane);
        participation.getSkippedSessions().add(first);

        service.setEventMemberSessions(EVENT_ID, JANE_ID, List.of(2L, 2L));
        assertThat(participation.getSkippedSessions()).containsExactly(second);

        service.setEventMemberSessions(EVENT_ID, JANE_ID, null);
        assertThat(participation.getSkippedSessions()).isEmpty();
    }

    @Test
    void should_refuse_the_sessions_of_another_event() {
        final EventSession first = session(1L, 1);
        final EventMember participation = participation(100L, jane);
        participation.getSkippedSessions().add(first);

        assertErrorCode("session_not_found",
                () -> service.setEventMemberSessions(EVENT_ID, JANE_ID, List.of(1L, 999L)));
        assertThat(participation.getSkippedSessions()).containsExactly(first);
    }

    @Test
    void should_trim_and_clear_the_comment() {
        final EventMember participation = participation(100L, jane);

        service.setEventMemberComment(EVENT_ID, JANE_ID, "  Great day ");
        assertThat(participation.getComment()).isEqualTo("Great day");

        service.setEventMemberComment(EVENT_ID, JANE_ID, "  ");
        assertThat(participation.getComment()).isNull();
    }

    @Test
    void should_limit_the_comment_length() {
        final EventMember participation = participation(100L, jane);
        final String longest = "a".repeat(EventMember.COMMENT_MAX_LENGTH);

        service.setEventMemberComment(EVENT_ID, JANE_ID, " " + longest + " ");
        assertThat(participation.getComment()).isEqualTo(longest);

        assertErrorCode("comment_too_long",
                () -> service.setEventMemberComment(EVENT_ID, JANE_ID, longest + "a"));
    }

    private EventMember participation(Long id, Member member) {
        final EventMember participation = new EventMember();
        participation.setId(id);
        participation.setEvent(event);
        participation.setMember(member);
        event.getParticipants().add(participation);
        return participation;
    }

    private EventSession session(Long id, int position) {
        final EventSession session = new EventSession();
        session.setId(id);
        session.setEvent(event);
        session.setPosition(position);
        session.setDurationMinutes(20);
        event.getSessions().add(session);
        return session;
    }

    private static EventSessionGroupInput group(Integer count, Integer minutes) {
        return new EventSessionGroupInput(count, minutes);
    }

}
