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
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.repository.BikeRepository;
import com.ccteam.graphql.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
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
class BikeServiceTest {

    @Mock
    private BikeRepository bikeRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MaintenanceService maintenanceService;
    @InjectMocks
    private BikeService service;

    private final Member jane = member(1L, "jane@example.com");
    private final Bike bike = bike(10L, jane);

    @BeforeEach
    void setUp() {
        lenient().when(bikeRepository.findById(10L)).thenReturn(Optional.of(bike));
        lenient().when(bikeRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void should_add_a_bike_to_a_member() {
        when(memberRepository.findByIdCustom(1L)).thenReturn(Optional.of(jane));

        final Bike added = service.addBikeToMember(1L, "Honda", "CBR", 600, 2005);

        assertThat(added.getMember()).isSameAs(jane);
        assertThat(added.getManufacturer()).isEqualTo("Honda");
        assertThat(added.getCurrent()).isFalse();
    }

    @Test
    void only_one_bike_is_the_current_one() {
        final Bike previous = bike(11L, jane);
        previous.setCurrent(true);
        when(bikeRepository.findByMemberIdAndCurrentTrueAndIdNot(1L, 10L)).thenReturn(List.of(previous));

        service.updateBike(10L, "Yamaha", "R6", 600, 2010, true);

        assertThat(bike.getCurrent()).isTrue();
        assertThat(previous.getCurrent()).isFalse();
        verify(bikeRepository).save(previous);
    }

    @Test
    void the_current_flag_is_kept_when_not_specified() {
        bike.setCurrent(true);

        service.updateBike(10L, "Yamaha", "R6", 600, 2010, null);

        assertThat(bike.getCurrent()).isTrue();
        verify(bikeRepository, never()).findByMemberIdAndCurrentTrueAndIdNot(any(), any());
    }

    @Test
    void should_delete_a_bike_with_its_maintenance_reminders() {
        assertThat(service.deleteBike(10L)).isSameAs(bike);

        verify(maintenanceService).deleteBikeMaintenanceReminders(10L);
        verify(bikeRepository).delete(bike);
    }

    @Test
    void should_refuse_unknown_member_and_bike() {
        assertErrorCode("member_not_found", () -> service.addBikeToMember(404L, "Honda", "CBR", 600, 2005));
        assertErrorCode("bike_not_found", () -> service.updateBike(404L, "Honda", "CBR", 600, 2005, null));
        assertErrorCode("bike_not_found", () -> service.deleteBike(404L));
    }

}
