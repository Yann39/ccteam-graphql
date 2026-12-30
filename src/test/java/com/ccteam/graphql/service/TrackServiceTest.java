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

import com.ccteam.graphql.entities.Circuit;
import com.ccteam.graphql.entities.Track;
import com.ccteam.graphql.repository.CircuitRepository;
import com.ccteam.graphql.repository.TrackRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TrackServiceTest {

    @Mock
    private TrackRepository trackRepository;
    @Mock
    private CircuitRepository circuitRepository;
    @InjectMocks
    private TrackService service;

    @Test
    void should_create_a_track_with_normalized_texts() {
        final Circuit circuit = new Circuit();
        when(circuitRepository.findById(1L)).thenReturn(Optional.of(circuit));
        when(trackRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        final Track track = service.createTrack(1L, " Club ", 3000, 84330, "  ", null);

        assertThat(track.getCircuit()).isSameAs(circuit);
        assertThat(track.getVariantName()).isEqualTo("Club");
        assertThat(track.getDistance()).isEqualTo(3000);
        assertThat(track.getLapRecord()).isEqualTo(84330);
        assertThat(track.getLapRecordInfo()).isNull();
        assertThat(track.getIconKey()).isNull();
    }

    @Test
    void should_refuse_a_missing_or_unknown_circuit() {
        assertErrorCode("circuit_required", () -> service.createTrack(null, null, 1, 1, null, null));
        assertErrorCode("circuit_not_found", () -> service.createTrack(404L, null, 1, 1, null, null));
        verify(trackRepository, never()).save(any());
    }

    @Test
    void should_refuse_an_unknown_track() {
        assertErrorCode("track_not_found", () -> service.getTrackById(404L));
        assertErrorCode("track_not_found", () -> service.updateTrack(404L, 1L, null, 1, 1, null, null));
        assertErrorCode("track_not_found", () -> service.deleteTrack(404L));
    }

}
