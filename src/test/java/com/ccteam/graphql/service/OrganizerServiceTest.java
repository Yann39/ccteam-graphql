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

import com.ccteam.graphql.entities.Organizer;
import com.ccteam.graphql.repository.OrganizerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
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
class OrganizerServiceTest {

    @Mock
    private OrganizerRepository organizerRepository;
    @InjectMocks
    private OrganizerService service;

    @Test
    void should_create_an_organizer_with_a_trimmed_name() {
        when(organizerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.createOrganizer(" Track Club ").getName()).isEqualTo("Track Club");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void should_refuse_a_blank_name(String name) {
        assertErrorCode("organizer_name_required", () -> service.createOrganizer(name));
    }

    @Test
    void should_refuse_a_duplicate() {
        when(organizerRepository.findByNameIgnoreCaseOrderByName("track club")).thenReturn(Optional.of(new Organizer()));

        assertErrorCode("organizer_already_exists", () -> service.createOrganizer("track club "));
        verify(organizerRepository, never()).save(any());
    }

}
