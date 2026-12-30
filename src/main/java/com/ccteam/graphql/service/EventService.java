/*
 * Copyright (c) 2024 by Yann39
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
import com.ccteam.graphql.config.graphql.CustomGraphQLException;
import com.ccteam.graphql.config.security.OwnershipGuard;
import com.ccteam.graphql.entities.*;
import com.ccteam.graphql.model.EventSessionGroupInput;
import com.ccteam.graphql.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * {@link Event} service.
 *
 * @author yann39
 * @since 1.0.0
 */
@Service
@Slf4j
public class EventService {

    /**
     * Upper bound on the number of sessions a single event may hold, a guard against a typo in a group count
     * ("500 x 20 min") generating thousands of rows.
     */
    private static final int MAX_SESSIONS_PER_EVENT = 50;

    /**
     * Upper bound on the duration of a single session, in minutes. Generous on purpose, endurance-style
     * events do exist, it is only there to reject nonsense.
     */
    private static final int MAX_SESSION_DURATION_MINUTES = 600;

    private static final String EVENT_NOT_FOUND_LOG =
            "Event with id {} not found in the database";
    private static final String MEMBER_NOT_FOUND_LOG =
            "Member with id {} not found in the database";
    private static final String TRACK_NOT_FOUND_LOG =
            "Track with id {} not found in the database";
    private static final String ORGANIZER_NOT_FOUND_LOG =
            "Organizer with id {} not found in the database";

    private final EventRepository eventRepository;
    private final TrackRepository trackRepository;
    private final MemberRepository memberRepository;
    private final BikeRepository bikeRepository;
    private final OrganizerRepository organizerRepository;
    private final EventReminderRepository eventReminderRepository;

    public EventService(EventRepository eventRepository, TrackRepository trackRepository,
                        MemberRepository memberRepository, BikeRepository bikeRepository,
                        OrganizerRepository organizerRepository, EventReminderRepository eventReminderRepository) {
        this.eventRepository = eventRepository;
        this.trackRepository = trackRepository;
        this.memberRepository = memberRepository;
        this.bikeRepository = bikeRepository;
        this.organizerRepository = organizerRepository;
        this.eventReminderRepository = eventReminderRepository;
    }

    /**
     * Get all events.
     *
     * @return A list of {@link Event} objects representing the events
     */
    public List<Event> getAllEvents() {
        return eventRepository.findAllCustom();
    }

    /**
     * Lightweight count of all events. USER-accessible
     * even when the caller is not yet a fully-validated MEMBER.
     */
    public long getEventsCount() {
        return eventRepository.count();
    }

    /**
     * Get all events in the specified year, based on event start date.
     *
     * @param year The year of the events to retrieve
     * @return A list of {@link Event} objects representing the events
     */
    public List<Event> getEventsByYear(int year) {
        return eventRepository.findByYearCustom(year);
    }

    /**
     * Get all events in the specified month and year, based on event start date.
     *
     * @param month The month of the events to retrieve as integer from 1 to 12 (January to December)
     * @param year  The year of the events to retrieve
     * @return A list of {@link Event} objects representing the events
     */
    public List<Event> getEventsByMonthAndYear(int month, int year) {
        return eventRepository.findByMonthAndYearCustom(month, year);
    }

    /**
     * Get all events in the specified day, month and year, based on event start date.
     *
     * @param day   The day of the events to retrieve
     * @param month The month of the events to retrieve as integer from 1 to 12 (January to December)
     * @param year  The year of the events to retrieve
     * @return A list of {@link Event} objects representing the events
     */
    public List<Event> getEventsByDayAndMonthAndYear(int day, int month, int year) {
        return eventRepository.findByDayAndMonthAndYearCustom(day, month, year);
    }

    /**
     * Get an event given its {@code id}.
     *
     * @param id The ID of the event to retrieve
     * @return An {@link Event} object representing the event
     */
    public Event getEventById(Long id) {
        final Optional<Event> eventOptional = eventRepository.findByIdCustom(id);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, id);
            throw new CustomGraphQLException("event_not_found", "Specified event has not been found in the database");
        }
        return eventOptional.get();
    }

    /**
     * Get all events with the specified {@code title}.
     *
     * @param title The event title
     * @return A list of {@link Event} objects representing the events
     */
    public List<Event> getEventsByTitle(String title) {
        return eventRepository.findByTitleCustom(title);
    }

    /**
     * Create a new event.
     *
     * @param title       The event title
     * @param description The event description
     * @param startDate   The start date of the event as ISO {@link String}
     * @param endDate     The end date of the event as ISO {@link String}
     * @param trackId     The ID of the {@link Track} where the event takes place
     * @param organizerId The ID of the organizer of the event
     * @param price       The event price
     * @param memberId    The ID of the {@link Member} who created that event
     * @return An {@link Event} object representing the event just created
     */
    @Transactional
    public Event createEvent(String title, String description, String startDate, String endDate, long trackId,
                             long organizerId, BigDecimal price, long memberId) {
        final Optional<Track> trackOptional = trackRepository.findByIdCustom(trackId);
        if (trackOptional.isEmpty()) {
            log.error(TRACK_NOT_FOUND_LOG, trackId);
            throw new CustomGraphQLException("track_not_found",
                    "Specified track ID has not been found in the database");
        }

        final Optional<Organizer> organizerOptional = organizerRepository.findById(organizerId);
        if (organizerOptional.isEmpty()) {
            log.error(ORGANIZER_NOT_FOUND_LOG, organizerId);
            throw new CustomGraphQLException("organizer_not_found",
                    "Specified organizer ID has not been found in the database");
        }

        final Optional<Member> memberOptional = memberRepository.findByIdCustom(memberId);
        if (memberOptional.isEmpty()) {
            log.error(MEMBER_NOT_FOUND_LOG, memberId);
            throw new CustomGraphQLException("member_not_found",
                    "Specified member ID has not been found in the database");
        }

        final Event event = new Event();
        event.setTitle(title);
        event.setDescription(description);
        event.setStartDate(LocalDateTime.parse(startDate));
        event.setEndDate(LocalDateTime.parse(endDate));
        event.setTrack(trackOptional.get());
        event.setOrganizer(organizerOptional.get());
        event.setPrice(price);
        event.setCreatedBy(memberOptional.get());
        event.setCreatedOn(DateTimeUtils.nowUtc());
        return eventRepository.save(event);
    }

    /**
     * Update the event represented by the given event ID with the specified data.
     *
     * @param eventId     The ID of the {@link Event} to update
     * @param title       The event title
     * @param description The event description
     * @param startDate   The start date of the event as ISO {@link String}
     * @param endDate     The end date of the event as ISO {@link String}
     * @param trackId     The ID of the {@link Track} where the event takes place
     * @param organizerId The ID of the organizer of the event
     * @param price       The event price
     * @param memberId    The ID of the {@link Member} who created that event
     * @return An {@link Event} object representing the event just updated
     */
    @Transactional
    public Event updateEvent(long eventId, String title, String description, String startDate, String endDate,
                             long trackId, long organizerId, BigDecimal price, long memberId) {
        final Optional<Event> eventOptional = eventRepository.findByIdCustom(eventId);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, eventId);
            throw new CustomGraphQLException("event_not_found",
                    "Specified event ID has not been found in the database");
        }

        final Optional<Track> trackOptional = trackRepository.findByIdCustom(trackId);
        if (trackOptional.isEmpty()) {
            log.error(TRACK_NOT_FOUND_LOG, trackId);
            throw new CustomGraphQLException("track_not_found",
                    "Specified track ID has not been found in the database");
        }

        final Optional<Organizer> organizerOptional = organizerRepository.findById(organizerId);
        if (organizerOptional.isEmpty()) {
            log.error(ORGANIZER_NOT_FOUND_LOG, organizerId);
            throw new CustomGraphQLException("organizer_not_found",
                    "Specified organizer ID has not been found in the database");
        }

        final Optional<Member> memberOptional = memberRepository.findByIdCustom(memberId);
        if (memberOptional.isEmpty()) {
            log.error(MEMBER_NOT_FOUND_LOG, memberId);
            throw new CustomGraphQLException("member_not_found",
                    "Specified member ID has not been found in the database");
        }

        final Event event = eventOptional.get();

        // a rescheduled event must have its reminder notifications sent again for the new date, so drop its sent-reminder stamps
        final LocalDateTime newStartDate = LocalDateTime.parse(startDate);
        if (!newStartDate.equals(event.getStartDate())) {
            eventReminderRepository.deleteByEventId(eventId);
        }

        event.setTitle(title);
        event.setDescription(description);
        event.setStartDate(newStartDate);
        event.setEndDate(LocalDateTime.parse(endDate));
        event.setTrack(trackOptional.get());
        event.setOrganizer(organizerOptional.get());
        event.setPrice(price);
        event.setModifiedBy(memberOptional.get());
        event.setModifiedOn(DateTimeUtils.nowUtc());
        return eventRepository.save(event);
    }

    /**
     * Delete the event represented by the given event ID.
     *
     * @param eventId The ID of the {@link Event} to delete
     * @return A {@link Event} object representing the event just deleted
     */
    @Transactional
    public Event deleteEvent(long eventId) {
        final Optional<Event> eventOptional = eventRepository.findByIdCustom(eventId);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, eventId);
            throw new CustomGraphQLException("event_not_found",
                    "Specified event ID has not been found in the database");
        }

        final Event event = eventOptional.get();
        // the sent-reminder stamps are useless once the event is gone
        eventReminderRepository.deleteByEventId(eventId);
        eventRepository.delete(event);
        return event;
    }

    /**
     * Mark the specified event as registered by the specified member.
     *
     * @param eventId  The event ID
     * @param memberId The member ID
     * @param bikeId   Optional bike id to pin to the participation, pass {@code null} to register without committing
     *                 to a bike (the member can pick later via {@link #setEventMemberBike}).
     *                 When non-null, the bike must belong to {@code memberId}.
     * @param authentication The current Spring Security authentication
     * @return An {@link Event} object representing the event just registered
     */
    @Transactional
    public Event registerToEvent(long eventId, long memberId, Long bikeId, Authentication authentication) throws CustomGraphQLException {

        // check that the event exists
        final Optional<Event> eventOptional = eventRepository.findByIdCustom(eventId);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, eventId);
            throw new CustomGraphQLException("event_not_found", "Specified event has not been found in the database");
        }

        // check that the member exists
        final Optional<Member> memberOptional = memberRepository.findByIdCustom(memberId);
        if (memberOptional.isEmpty()) {
            log.error(MEMBER_NOT_FOUND_LOG, memberId);
            throw new CustomGraphQLException("member_not_found", "Specified member has not been found in the database");
        }

        OwnershipGuard.checkOwnerOrAdmin(memberOptional.get(), authentication);

        final Event event = eventOptional.get();

        // check that the member is not already registered to the event
        if (event.getParticipants().stream().anyMatch(em -> em.getMember().getId().equals(memberId))) {
            log.error("Member with id {} already registered to event id {}", memberId, eventId);
            throw new CustomGraphQLException("member_already_registered_to_event",
                    "Specified member is already registered to specified event");
        }

        // resolve and validate the optional bike, must belong to the same member
        final Bike bike = bikeId != null ? resolveOwnedBike(bikeId, memberId) : null;

        // create new participation and add it to the event (JPA will handle the rest via cascade)
        final EventMember participation = new EventMember();
        participation.setEvent(event);
        participation.setMember(memberOptional.get());
        participation.setBike(bike);
        participation.setCreatedOn(DateTimeUtils.nowUtc());
        event.getParticipants().add(participation);

        // save the event to persist the new participation
        return eventRepository.save(event);
    }

    /**
     * Change (or clear, by passing {@code null}) the bike pinned to the participation of {@code memberId}
     * in event {@code eventId}. The member must already be registered to the event, and the bike (if any)
     * must belong to {@code memberId}.
     *
     * @param eventId  The event id
     * @param memberId The member id
     * @param bikeId   The bike id to pin, or {@code null} to clear
     * @return The updated {@link Event}
     */
    @Transactional
    public Event setEventMemberBike(long eventId, long memberId, Long bikeId) throws CustomGraphQLException {

        final Optional<Event> eventOptional = eventRepository.findByIdCustom(eventId);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, eventId);
            throw new CustomGraphQLException("event_not_found", "Specified event has not been found in the database");
        }

        final Event event = eventOptional.get();

        final Optional<EventMember> participationOptional = event.getParticipants().stream()
                .filter(em -> em.getMember().getId().equals(memberId)).findFirst();
        if (participationOptional.isEmpty()) {
            log.error("Member with id {} is not registered to event id {}, cannot set bike", memberId, eventId);
            throw new CustomGraphQLException("member_not_registered_to_event",
                    "Specified member is not registered to specified event");
        }

        final Bike bike = bikeId != null ? resolveOwnedBike(bikeId, memberId) : null;
        participationOptional.get().setBike(bike);

        return eventRepository.save(event);
    }

    /**
     * Replace the session schedule of event {@code eventId} with the given groups.
     * <p>
     * Groups are how a track day is described ("5 sessions of 20 min and 1 of 25"), they are expanded here into
     * one {@link EventSession} per session so participants can tick individual sessions. Passing an empty list
     * clears the schedule.
     * <p>
     * Rebuilding the schedule deletes the previous sessions, which would break the join rows pointing at them,
     * so participants' skipped sessions are re-applied by rank afterwards. That way merely correcting a schedule
     * doesn't silently discard what members already declared.
     *
     * @param eventId The event id
     * @param groups  The session groups to expand, may be empty to clear the schedule
     * @return The updated {@link Event}
     */
    @Transactional
    public Event setEventSessions(long eventId, List<EventSessionGroupInput> groups) throws CustomGraphQLException {

        final Optional<Event> eventOptional = eventRepository.findByIdCustom(eventId);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, eventId);
            throw new CustomGraphQLException("event_not_found", "Specified event has not been found in the database");
        }

        final List<EventSessionGroupInput> safeGroups = groups == null ? List.of() : groups;
        validateSessionGroups(safeGroups);

        final Event event = eventOptional.get();

        // remember, per participation, which session ranks were marked as skipped, then drop the join rows
        // so the sessions they point at can be deleted
        final Map<Long, Set<Integer>> skippedPositionsByParticipation = new HashMap<>();
        for (final EventMember participation : event.getParticipants()) {
            if (participation.getSkippedSessions().isEmpty()) {
                continue;
            }
            skippedPositionsByParticipation.put(participation.getId(), participation.getSkippedSessions().stream()
                    .map(EventSession::getPosition)
                    .collect(Collectors.toSet()));
            participation.getSkippedSessions().clear();
        }

        // drop the old schedule and flush, so orphan removal deletes those rows before the new ones are inserted
        event.getSessions().clear();
        eventRepository.saveAndFlush(event);

        int position = 1;
        for (final EventSessionGroupInput group : safeGroups) {
            for (int i = 0; i < group.count(); i++) {
                final EventSession session = new EventSession();
                session.setEvent(event);
                session.setPosition(position++);
                session.setDurationMinutes(group.durationMinutes());
                event.getSessions().add(session);
            }
        }

        // flush again so the new sessions get their ids, they are needed to rebuild the join rows below
        eventRepository.saveAndFlush(event);

        if (!skippedPositionsByParticipation.isEmpty()) {
            for (final EventMember participation : event.getParticipants()) {
                final Set<Integer> positions = skippedPositionsByParticipation.get(participation.getId());
                if (positions == null) {
                    continue;
                }
                event.getSessions().stream()
                        .filter(session -> positions.contains(session.getPosition()))
                        .forEach(participation.getSkippedSessions()::add);
            }
        }

        return eventRepository.save(event);
    }

    /**
     * Set which sessions of event {@code eventId} the given member did <em>not</em> ride.
     * <p>
     * Absences are stored rather than attendances, so an empty list means "rode everything", which is the
     * default state of a participation and the one the UI shows with every session ticked.
     *
     * @param eventId           The event id
     * @param memberId          The member id, must already be registered to the event
     * @param skippedSessionIds The ids of the sessions the member skipped, all must belong to this event
     * @return The updated {@link Event}
     */
    @Transactional
    public Event setEventMemberSessions(long eventId, long memberId, List<Long> skippedSessionIds)
            throws CustomGraphQLException {

        final Optional<Event> eventOptional = eventRepository.findByIdCustom(eventId);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, eventId);
            throw new CustomGraphQLException("event_not_found", "Specified event has not been found in the database");
        }

        final Event event = eventOptional.get();

        final Optional<EventMember> participationOptional = event.getParticipants().stream()
                .filter(em -> em.getMember().getId().equals(memberId)).findFirst();
        if (participationOptional.isEmpty()) {
            log.error(MEMBER_NOT_FOUND_LOG, memberId);
            throw new CustomGraphQLException("member_not_registered_to_event",
                    "Specified member is not registered to specified event");
        }

        final Set<Long> requestedIds = skippedSessionIds == null ? Set.of() : new HashSet<>(skippedSessionIds);

        // only sessions belonging to this event may be referenced, this is what stops a participation from
        // being attached to another event's sessions
        final Set<EventSession> skipped = event.getSessions().stream()
                .filter(session -> requestedIds.contains(session.getId()))
                .collect(Collectors.toSet());
        if (skipped.size() != requestedIds.size()) {
            log.error("Some of the sessions {} do not belong to event id {}", requestedIds, eventId);
            throw new CustomGraphQLException("session_not_found",
                    "Some of the specified sessions do not belong to the specified event");
        }

        final EventMember participation = participationOptional.get();
        participation.getSkippedSessions().clear();
        participation.getSkippedSessions().addAll(skipped);

        return eventRepository.save(event);
    }

    /**
     * Set the comment of the given member about their participation to event {@code eventId}.
     *
     * @param eventId  The event id
     * @param memberId The member id, must already be registered to the event
     * @param comment  The comment, a blank or {@code null} value clears it
     * @return The updated {@link Event}
     */
    @Transactional
    public Event setEventMemberComment(long eventId, long memberId, String comment) throws CustomGraphQLException {
        final Optional<Event> eventOptional = eventRepository.findByIdCustom(eventId);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, eventId);
            throw new CustomGraphQLException("event_not_found", "Specified event has not been found in the database");
        }

        final Event event = eventOptional.get();

        final Optional<EventMember> participationOptional = event.getParticipants().stream()
                .filter(em -> em.getMember().getId().equals(memberId)).findFirst();
        if (participationOptional.isEmpty()) {
            log.error(MEMBER_NOT_FOUND_LOG, memberId);
            throw new CustomGraphQLException("member_not_registered_to_event",
                    "Specified member is not registered to specified event");
        }

        final String trimmed = comment == null || comment.isBlank() ? null : comment.trim();
        if (trimmed != null && trimmed.length() > EventMember.COMMENT_MAX_LENGTH) {
            throw new CustomGraphQLException("comment_too_long",
                    "The comment cannot exceed " + EventMember.COMMENT_MAX_LENGTH + " characters");
        }
        participationOptional.get().setComment(trimmed);

        return eventRepository.save(event);
    }

    /**
     * Validate the session groups submitted for a schedule, rejecting non-positive or absurd values, and
     * capping the total number of sessions so a typo cannot generate thousands of rows.
     */
    private void validateSessionGroups(List<EventSessionGroupInput> groups) throws CustomGraphQLException {
        // a long, the sum of huge counts would overflow an int and pass under the limit
        long total = 0;
        for (final EventSessionGroupInput group : groups) {
            if (group == null || group.count() == null || group.durationMinutes() == null
                    || group.count() < 1 || group.durationMinutes() < 1
                    || group.durationMinutes() > MAX_SESSION_DURATION_MINUTES) {
                log.error("Invalid session group received : {}", group);
                throw new CustomGraphQLException("invalid_session_group",
                        "Session count and duration must be positive, and duration at most "
                                + MAX_SESSION_DURATION_MINUTES + " minutes");
            }
            total += group.count();
        }
        if (total > MAX_SESSIONS_PER_EVENT) {
            log.error("Too many sessions requested for a single event : {}", total);
            throw new CustomGraphQLException("too_many_sessions",
                    "An event cannot hold more than " + MAX_SESSIONS_PER_EVENT + " sessions");
        }
    }

    /**
     * Load the bike with the given id and verify it belongs to the specified member.
     * Throws {@code bike_not_found} when the bike doesn't exist, and {@code bike_not_owned} when it belongs to
     * someone else, the latter is the kind of cross-member tampering we explicitly want to forbid here.
     *
     * @return The bike corresponding to the specified id, if it exists and belongs to the specified member
     */
    private Bike resolveOwnedBike(long bikeId, long memberId) {
        final Optional<Bike> bikeOptional = bikeRepository.findById(bikeId);
        if (bikeOptional.isEmpty()) {
            log.error("Bike with id {} not found in the database", bikeId);
            throw new CustomGraphQLException("bike_not_found", "Specified bike has not been found in the database");
        }
        final Bike bike = bikeOptional.get();
        if (bike.getMember() == null || !bike.getMember().getId().equals(memberId)) {
            log.error("Bike id {} does not belong to member id {}, refusing", bikeId, memberId);
            throw new CustomGraphQLException("bike_not_owned", "Specified bike does not belong to the specified member");
        }
        return bike;
    }

    /**
     * Mark the specified event as not registered by the specified member.
     *
     * @param eventId  The event ID
     * @param memberId The member ID
     * @param authentication The current Spring Security authentication
     * @return An {@link Event} object representing the event just unregistered
     */
    @Transactional
    public Event unregisterFromEvent(long eventId, long memberId, Authentication authentication) throws CustomGraphQLException {

        // check that event exists
        final Optional<Event> eventOptional = eventRepository.findByIdCustom(eventId);
        if (eventOptional.isEmpty()) {
            log.error(EVENT_NOT_FOUND_LOG, eventId);
            throw new CustomGraphQLException("event_not_found", "Specified event has not been found in the database");
        }

        // check that member exists
        final Optional<Member> memberOptional = memberRepository.findById(memberId);
        if (memberOptional.isEmpty()) {
            log.error(MEMBER_NOT_FOUND_LOG, memberId);
            throw new CustomGraphQLException("member_not_found", "Specified member has not been found in the database");
        }

        OwnershipGuard.checkOwnerOrAdmin(memberOptional.get(), authentication);

        final Event event = eventOptional.get();

        // check that the member is indeed registered to the event
        final Optional<EventMember> participationOptional = event.getParticipants().stream()
                .filter(em -> em.getMember().getId().equals(memberId)).findFirst();
        if (participationOptional.isEmpty()) {
            log.error("Member with id {} is not registered to event id {}, cannot unregister", memberId, eventId);
            throw new CustomGraphQLException("member_not_registered_to_event",
                    "Specified member is not registered to specified event");
        }

        // remove the participation from the event (JPA will handle the rest via orphanRemoval)
        event.getParticipants().remove(participationOptional.get());

        // save the event to persist the removal
        return eventRepository.save(event);
    }

}