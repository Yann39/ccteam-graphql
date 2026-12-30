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
import com.ccteam.graphql.entities.LapRecord;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.entities.Track;
import com.ccteam.graphql.repository.BikeRepository;
import com.ccteam.graphql.repository.LapRecordRepository;
import com.ccteam.graphql.repository.MemberRepository;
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

import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static com.ccteam.graphql.TestFixtures.authentication;
import static com.ccteam.graphql.TestFixtures.bike;
import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LapRecordServiceTest {

    private static final String DATE = "2026-07-13T10:00:00";
    // the case of the e-mail address is ignored
    private static final Authentication JANE = authentication("JANE@example.com", Member.Role.ROLE_MEMBER);
    private static final Authentication JOHN = authentication("john@example.com", Member.Role.ROLE_MEMBER);
    private static final Authentication ADMIN = authentication("admin@example.com", Member.Role.ROLE_ADMIN);

    @Mock
    private LapRecordRepository lapRecordRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private TrackRepository trackRepository;
    @Mock
    private BikeRepository bikeRepository;
    @InjectMocks
    private LapRecordService service;

    private final Member jane = member(1L, "jane@example.com");
    private final Bike bike = bike(10L, jane);
    private final Track track = new Track();

    @BeforeEach
    void setUp() {
        lenient().when(memberRepository.findByIdCustom(1L)).thenReturn(Optional.of(jane));
        lenient().when(trackRepository.findByIdCustom(3L)).thenReturn(Optional.of(track));
        lenient().when(bikeRepository.findById(10L)).thenReturn(Optional.of(bike));
        lenient().when(lapRecordRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {"-, true", "true, true", "false, false"})
    void a_lap_record_is_public_by_default(Boolean isPublic, boolean expected) {
        final LapRecord created = service.createLapRecord(1L, 3L, 10L, DATE, 95_120, "Dry", "PB", isPublic, JANE);

        assertThat(created.getIsPublic()).isEqualTo(expected);
        assertThat(created.getMember()).isSameAs(jane);
        assertThat(created.getTrack()).isSameAs(track);
        assertThat(created.getBike()).isSameAs(bike);
        assertThat(created.getRecordDate()).isEqualTo(DATE);
        assertThat(created.getLapTime()).isEqualTo(95_120);
    }

    @Test
    void updating_without_visibility_keeps_a_private_record_private() {
        final LapRecord existing = existingRecord();
        existing.setIsPublic(false);

        service.updateLapRecord(5L, 3L, 10L, DATE, 94_000, null, null, null, JANE);

        assertThat(existing.getIsPublic()).isFalse();
        assertThat(existing.getLapTime()).isEqualTo(94_000);
        assertThat(existing.getModifiedOn()).isNotNull();
    }

    @Test
    void a_member_cannot_modify_the_lap_records_of_another_member() {
        final LapRecord existing = existingRecord();

        assertErrorCode("forbidden", () -> service.createLapRecord(1L, 3L, 10L, DATE, 1, null, null, null, JOHN));
        assertErrorCode("forbidden", () -> service.updateLapRecord(5L, 3L, 10L, DATE, 1, null, null, null, JOHN));
        assertErrorCode("forbidden", () -> service.deleteLapRecord(5L, JOHN));

        assertThat(existing.getLapTime()).isEqualTo(95_120);
        verify(lapRecordRepository, never()).save(any());
        verify(lapRecordRepository, never()).delete(any());
    }

    @Test
    void the_owner_and_the_admins_can_delete_a_lap_record() {
        final LapRecord existing = existingRecord();

        assertThat(service.deleteLapRecord(5L, JANE)).isSameAs(existing);
        assertThat(service.deleteLapRecord(5L, ADMIN)).isSameAs(existing);
    }

    @Test
    void a_member_cannot_use_the_bike_of_another_member() {
        final LapRecord existing = existingRecord();
        final Bike other = bike(11L, member(2L, "john@example.com"));
        when(bikeRepository.findById(11L)).thenReturn(Optional.of(other));

        assertErrorCode("forbidden", () -> service.createLapRecord(1L, 3L, 11L, DATE, 1, null, null, null, JANE));
        assertErrorCode("forbidden", () -> service.updateLapRecord(5L, 3L, 11L, DATE, 1, null, null, null, JANE));
        verify(lapRecordRepository, never()).save(any());

        // unless it is already the one of the lap record, or for an admin
        service.updateLapRecord(5L, 3L, 11L, DATE, 1, null, null, null, ADMIN);
        assertThat(existing.getBike()).isSameAs(other);
        service.updateLapRecord(5L, 3L, 11L, DATE, 94_000, null, null, null, JANE);
        assertThat(existing.getLapTime()).isEqualTo(94_000);
    }

    @ParameterizedTest
    @CsvSource({"404, 3, 10, member_not_found", "1, 404, 10, track_not_found", "1, 3, 404, bike_not_found"})
    void should_refuse_unknown_references(long memberId, long trackId, long bikeId, String code) {
        assertErrorCode(code, () -> service.createLapRecord(memberId, trackId, bikeId, DATE, 1, null, null, null, JANE));
        verify(lapRecordRepository, never()).save(any());
    }

    @Test
    void should_refuse_an_unknown_lap_record() {
        assertErrorCode("lap_record_not_found",
                () -> service.updateLapRecord(404L, 3L, 10L, DATE, 1, null, null, null, JANE));
        assertErrorCode("lap_record_not_found", () -> service.deleteLapRecord(404L, JANE));
    }

    private LapRecord existingRecord() {
        final LapRecord existing = new LapRecord();
        existing.setMember(jane);
        existing.setBike(bike);
        existing.setLapTime(95_120);
        when(lapRecordRepository.findByIdCustom(5L)).thenReturn(Optional.of(existing));
        return existing;
    }

}
