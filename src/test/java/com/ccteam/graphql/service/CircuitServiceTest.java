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
import com.ccteam.graphql.entities.Country;
import com.ccteam.graphql.repository.CircuitRepository;
import com.ccteam.graphql.repository.CountryRepository;
import com.ccteam.graphql.repository.TrackRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CircuitServiceTest {

    @Mock
    private CircuitRepository circuitRepository;
    @Mock
    private CountryRepository countryRepository;
    @Mock
    private TrackRepository trackRepository;
    @InjectMocks
    private CircuitService service;

    private final Circuit circuit = new Circuit();

    @Test
    void should_resolve_the_country_whatever_the_case_of_its_code() {
        final Country france = new Country("FR", "France", "France");
        when(countryRepository.findById("FR")).thenReturn(Optional.of(france));
        when(circuitRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        final Circuit created = service.createCircuit("Bresse", "fr", BigDecimal.ONE, BigDecimal.TEN, "https://bresse");

        assertThat(created.getCountry()).isSameAs(france);
        assertThat(created.getLatitude()).isEqualTo(BigDecimal.ONE);
        assertThat(created.getLongitude()).isEqualTo(BigDecimal.TEN);
    }

    @Test
    void should_refuse_a_missing_or_unknown_country() {
        assertErrorCode("country_required", () -> service.createCircuit("Bresse", null, null, null, null));
        assertErrorCode("country_required", () -> service.createCircuit("Bresse", " ", null, null, null));
        assertErrorCode("country_not_found", () -> service.createCircuit("Bresse", "XX", null, null, null));
        verify(circuitRepository, never()).save(any());
    }

    @Test
    void should_delete_a_circuit_without_tracks() {
        when(circuitRepository.findByIdCustom(1L)).thenReturn(Optional.of(circuit));

        assertThat(service.deleteCircuit(1L)).isSameAs(circuit);
        verify(circuitRepository).delete(circuit);
    }

    @Test
    void should_refuse_to_delete_a_circuit_that_still_has_tracks() {
        when(circuitRepository.findByIdCustom(1L)).thenReturn(Optional.of(circuit));
        when(trackRepository.existsByCircuit_Id(1L)).thenReturn(true);

        assertErrorCode("circuit_has_versions", () -> service.deleteCircuit(1L));
        verify(circuitRepository, never()).delete(any());
    }

    @Test
    void should_refuse_an_unknown_circuit() {
        assertErrorCode("circuit_not_found", () -> service.getCircuitById(404L));
        assertErrorCode("circuit_not_found", () -> service.updateCircuit(404L, "Bresse", "FR", null, null, null));
        assertErrorCode("circuit_not_found", () -> service.deleteCircuit(404L));
    }

}
