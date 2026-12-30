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

import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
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
        final LapRecord created = service.createLapRecord(1L, 3L, 10L, DATE, 95_120, "Dry", "PB", isPublic);

        assertThat(created.getIsPublic()).isEqualTo(expected);
        assertThat(created.getMember()).isSameAs(jane);
        assertThat(created.getTrack()).isSameAs(track);
        assertThat(created.getBike()).isSameAs(bike);
        assertThat(created.getRecordDate()).isEqualTo(DATE);
        assertThat(created.getLapTime()).isEqualTo(95_120);
    }

    @Test
    void updating_without_visibility_keeps_a_private_record_private() {
        final LapRecord existing = new LapRecord();
        existing.setIsPublic(false);
        when(lapRecordRepository.findByIdCustom(5L)).thenReturn(Optional.of(existing));

        service.updateLapRecord(5L, 3L, 10L, DATE, 94_000, null, null, null);

        assertThat(existing.getIsPublic()).isFalse();
        assertThat(existing.getLapTime()).isEqualTo(94_000);
        assertThat(existing.getModifiedOn()).isNotNull();
    }

    @ParameterizedTest
    @CsvSource({"404, 3, 10, member_not_found", "1, 404, 10, track_not_found", "1, 3, 404, bike_not_found"})
    void should_refuse_unknown_references(long memberId, long trackId, long bikeId, String code) {
        assertErrorCode(code, () -> service.createLapRecord(memberId, trackId, bikeId, DATE, 1, null, null, null));
        verify(lapRecordRepository, never()).save(any());
    }

    @Test
    void should_refuse_an_unknown_lap_record() {
        assertErrorCode("lap_record_not_found",
                () -> service.updateLapRecord(404L, 3L, 10L, DATE, 1, null, null, null));
        assertErrorCode("lap_record_not_found", () -> service.deleteLapRecord(404L));
    }

}
