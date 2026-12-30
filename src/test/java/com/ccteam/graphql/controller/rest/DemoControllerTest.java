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

package com.ccteam.graphql.controller.rest;

import com.ccteam.graphql.config.demo.DemoProperties;
import com.ccteam.graphql.config.security.JWTTokenUtils;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DemoControllerTest {

    private static final String EMAIL = "demo@example.com";

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private JWTTokenUtils jwtTokenUtils;

    private DemoController controller;

    @BeforeEach
    void setUp() {
        controller = new DemoController(new DemoProperties(), memberRepository, jwtTokenUtils);
    }

    @Test
    void should_return_a_token_for_the_demo_account() {
        final Member demo = member(1L, EMAIL);
        demo.setRole(Member.Role.ROLE_DEMO);
        when(memberRepository.findWithParticipationsByEmail(EMAIL)).thenReturn(Optional.of(demo));
        when(jwtTokenUtils.generateToken(EMAIL, "ROLE_DEMO")).thenReturn("jwt");

        assertThat(controller.demoLogin().getBody()).isEqualTo(new DemoController.DemoLoginResponse("jwt", EMAIL));
    }

    @Test
    void should_never_give_a_token_for_an_account_without_the_demo_role() {
        final Member admin = member(1L, EMAIL);
        admin.setRole(Member.Role.ROLE_ADMIN);
        when(memberRepository.findWithParticipationsByEmail(EMAIL)).thenReturn(Optional.of(admin), Optional.empty());

        assertThat(controller.demoLogin().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(controller.demoLogin().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        verifyNoInteractions(jwtTokenUtils);
    }

}
