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

package com.ccteam.graphql.controller.graphql;

import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.service.MemberService;
import com.ccteam.graphql.service.TrustedDeviceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;

import static com.ccteam.graphql.TestFixtures.assertErrorCode;
import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Who can edit which profile, the rest of the controller only delegates to the service.
 */
@ExtendWith(MockitoExtension.class)
class MemberControllerTest {

    private static final String EMAIL = "jane@example.com";
    private static final Authentication JANE = authentication("JANE@example.com", Member.Role.ROLE_MEMBER);
    private static final Authentication JOHN = authentication("john@example.com", Member.Role.ROLE_MEMBER);
    private static final Authentication ADMIN = authentication("admin@example.com", Member.Role.ROLE_ADMIN);

    @Mock
    private MemberService memberService;
    @Mock
    private TrustedDeviceService trustedDeviceService;
    @InjectMocks
    private MemberController controller;

    @BeforeEach
    void setUp() {
        lenient().when(memberService.getMemberById(1L)).thenReturn(member(1L, EMAIL));
    }

    @Test
    void a_member_can_edit_their_own_profile() {
        update(Member.Role.ROLE_MEMBER, JANE);
        controller.setMemberPalette(1L, 3, JANE);

        verifyUpdated(Member.Role.ROLE_MEMBER);
        verify(memberService).setMemberPalette(1L, 3);
    }

    @Test
    void a_member_cannot_edit_another_profile() {
        assertErrorCode("forbidden", () -> update(Member.Role.ROLE_MEMBER, JOHN));
        assertErrorCode("forbidden", () -> controller.setMemberPalette(1L, 3, JOHN));

        verifyNotUpdated();
        verify(memberService, never()).setMemberPalette(anyLong(), any());
    }

    @Test
    void a_member_cannot_change_their_own_role() {
        assertErrorCode("forbidden", () -> update(Member.Role.ROLE_ADMIN, JANE));

        verifyNotUpdated();
    }

    @Test
    void an_admin_can_edit_any_profile_and_role() {
        update(Member.Role.ROLE_GUEST, ADMIN);

        verifyUpdated(Member.Role.ROLE_GUEST);
    }

    @Test
    void a_member_only_revokes_their_own_devices() {
        when(memberService.getMemberByEmail("john@example.com")).thenReturn(member(2L, "john@example.com"));
        when(trustedDeviceService.revoke(2L, 5L)).thenReturn(true);

        assertThat(controller.revokeTrustedDevice(5L, JOHN)).isTrue();
    }

    private void update(Member.Role role, Authentication caller) {
        controller.updateMember(1L, "Jane", "Doe", EMAIL, "079", null, null, 7, role, caller);
    }

    private void verifyUpdated(Member.Role role) {
        verify(memberService).updateMember(1L, "Jane", "Doe", EMAIL, "079", 7, null, null, role);
    }

    private void verifyNotUpdated() {
        verify(memberService, never()).updateMember(anyLong(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    private static Authentication authentication(String email, Member.Role role) {
        return UsernamePasswordAuthenticationToken.authenticated(email, null, List.of(role));
    }

}
