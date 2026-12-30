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
import org.springframework.security.core.Authentication;

import java.util.List;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BikeServiceTest {

    // the case of the e-mail address is ignored
    private static final Authentication JANE = authentication("JANE@example.com", Member.Role.ROLE_MEMBER);
    private static final Authentication JOHN = authentication("john@example.com", Member.Role.ROLE_MEMBER);
    private static final Authentication ADMIN = authentication("admin@example.com", Member.Role.ROLE_ADMIN);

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

        final Bike added = service.addBikeToMember(1L, "Honda", "CBR", 600, 2005, JANE);

        assertThat(added.getMember()).isSameAs(jane);
        assertThat(added.getManufacturer()).isEqualTo("Honda");
        assertThat(added.getCurrent()).isFalse();
    }

    @Test
    void only_one_bike_is_the_current_one() {
        final Bike previous = bike(11L, jane);
        previous.setCurrent(true);
        when(bikeRepository.findByMemberIdAndCurrentTrueAndIdNot(1L, 10L)).thenReturn(List.of(previous));

        service.updateBike(10L, "Yamaha", "R6", 600, 2010, true, JANE);

        assertThat(bike.getCurrent()).isTrue();
        assertThat(previous.getCurrent()).isFalse();
        verify(bikeRepository).save(previous);
    }

    @Test
    void the_current_flag_is_kept_when_not_specified() {
        bike.setCurrent(true);

        service.updateBike(10L, "Yamaha", "R6", 600, 2010, null, JANE);

        assertThat(bike.getCurrent()).isTrue();
        verify(bikeRepository, never()).findByMemberIdAndCurrentTrueAndIdNot(any(), any());
    }

    @Test
    void should_delete_a_bike_with_its_maintenance_reminders() {
        assertThat(service.deleteBike(10L, JANE)).isSameAs(bike);

        verify(maintenanceService).deleteBikeMaintenanceReminders(10L);
        verify(bikeRepository).delete(bike);
    }

    @Test
    void a_member_cannot_modify_the_bikes_of_another_member() {
        when(memberRepository.findByIdCustom(1L)).thenReturn(Optional.of(jane));

        assertErrorCode("forbidden", () -> service.addBikeToMember(1L, "Honda", "CBR", 600, 2005, JOHN));
        assertErrorCode("forbidden", () -> service.updateBike(10L, "Honda", "CBR", 600, 2005, true, JOHN));
        assertErrorCode("forbidden", () -> service.deleteBike(10L, JOHN));

        assertThat(bike.getManufacturer()).isEqualTo("Yamaha");
        verify(bikeRepository, never()).save(any());
        verify(bikeRepository, never()).delete(any());
        verifyNoInteractions(maintenanceService);
    }

    @Test
    void an_admin_can_modify_any_bike() {
        when(memberRepository.findByIdCustom(1L)).thenReturn(Optional.of(jane));

        assertThat(service.addBikeToMember(1L, "Honda", "CBR", 600, 2005, ADMIN).getMember()).isSameAs(jane);
        assertThat(service.updateBike(10L, "Honda", "CBR", 600, 2005, null, ADMIN).getManufacturer()).isEqualTo("Honda");
        assertThat(service.deleteBike(10L, ADMIN)).isSameAs(bike);
    }

    @Test
    void only_an_admin_can_modify_a_bike_without_owner() {
        bike.setMember(null);

        assertErrorCode("forbidden", () -> service.deleteBike(10L, JANE));
        assertThat(service.deleteBike(10L, ADMIN)).isSameAs(bike);
    }

    @Test
    void should_refuse_unknown_member_and_bike() {
        assertErrorCode("member_not_found", () -> service.addBikeToMember(404L, "Honda", "CBR", 600, 2005, JANE));
        assertErrorCode("bike_not_found", () -> service.updateBike(404L, "Honda", "CBR", 600, 2005, null, JANE));
        assertErrorCode("bike_not_found", () -> service.deleteBike(404L, JANE));
    }

}
