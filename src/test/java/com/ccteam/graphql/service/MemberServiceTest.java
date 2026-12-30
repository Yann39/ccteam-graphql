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

import com.ccteam.graphql.entities.Attachment;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.entities.MembershipFee;
import com.ccteam.graphql.enums.BoardRole;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.repository.MembershipFeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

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
class MemberServiceTest {

    private static final String EMAIL = "jane@example.com";
    /**
     * "avatar" in base64.
     */
    private static final String AVATAR_BASE64 = "YXZhdGFy";
    private static final byte[] AVATAR = {'a', 'v', 'a', 't', 'a', 'r'};

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MembershipFeeRepository membershipFeeRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private MaintenanceService maintenanceService;
    @InjectMocks
    private MemberService service;

    private final Member jane = member(1L, EMAIL);

    @BeforeEach
    void setUp() {
        lenient().when(memberRepository.findByIdCustom(1L)).thenReturn(Optional.of(jane));
        lenient().when(memberRepository.findByEmailCustom(EMAIL)).thenReturn(Optional.of(jane));
        lenient().when(memberRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(membershipFeeRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void should_refuse_an_unknown_member() {
        final String code = "member_not_found";

        assertErrorCode(code, () -> service.getMemberById(404L));
        assertErrorCode(code, () -> service.getMemberByEmail("unknown@example.com"));
        assertErrorCode(code, () -> service.updateMember(404L, "A", "B", EMAIL, null, null, null, null, null));
        assertErrorCode(code, () -> service.deleteMember(404L));
        assertErrorCode(code, () -> service.setBoardRole(404L, null));
        assertErrorCode(code, () -> service.setMemberPalette(404L, 1));
        assertErrorCode(code, () -> service.changePasscode("unknown@example.com", "123456", "654321"));
        assertErrorCode(code, () -> service.addMembershipFee(404L, 2026, 50f, true));
    }

    // ---- creation, update, deletion ----

    @Test
    void should_create_a_member_with_an_avatar() {
        final Member created = service.createMember("John", "Doe", "john@example.com", "079", 46, AVATAR_BASE64,
                "john.png", Member.Role.ROLE_GUEST);

        assertThat(created.getEmail()).isEqualTo("john@example.com");
        assertThat(created.getRiderNumber()).isEqualTo(46);
        assertThat(created.getRole()).isEqualTo(Member.Role.ROLE_GUEST);
        assertThat(created.getAvatar().getFile()).isEqualTo(AVATAR);
        assertThat(created.getAvatar().getFilename()).isEqualTo("john.png");
    }

    @Test
    void should_refuse_an_email_already_used() {
        assertErrorCode("member_email_already_exist",
                () -> service.createMember("J", "D", EMAIL, null, null, null, null, Member.Role.ROLE_USER));
        verify(memberRepository, never()).save(any());
    }

    @Test
    void updating_without_avatar_keeps_the_current_one() {
        final Attachment avatar = new Attachment();
        jane.setAvatar(avatar);

        service.updateMember(1L, "Janet", "Doe", EMAIL, null, 7, null, null, Member.Role.ROLE_MEMBER);

        assertThat(jane.getFirstName()).isEqualTo("Janet");
        assertThat(jane.getAvatar()).isSameAs(avatar);
    }

    @Test
    void updating_the_avatar_reuses_the_existing_attachment() {
        final Attachment avatar = new Attachment();
        jane.setAvatar(avatar);

        service.updateMember(1L, "Jane", "Doe", EMAIL, null, null, AVATAR_BASE64, "new.png", Member.Role.ROLE_MEMBER);

        assertThat(jane.getAvatar()).isSameAs(avatar);
        assertThat(avatar.getFile()).isEqualTo(AVATAR);
        assertThat(avatar.getFilename()).isEqualTo("new.png");
        // part of the ETag of the avatar endpoint
        assertThat(avatar.getUploadDate()).isNotNull();
    }

    @Test
    void should_refuse_an_avatar_that_is_not_base64() {
        assertErrorCode("invalid_avatar", () -> service.updateMember(1L, "Jane", "Doe", EMAIL, null, null,
                "not base64!", "a.png", Member.Role.ROLE_MEMBER));
        verify(memberRepository, never()).save(any());
    }

    @Test
    void should_delete_a_member_with_the_maintenance_reminders_of_their_bikes() {
        jane.setBikes(Set.of(bike(10L, jane), bike(11L, jane)));

        assertThat(service.deleteMember(1L)).isSameAs(jane);

        verify(maintenanceService).deleteBikeMaintenanceReminders(10L);
        verify(maintenanceService).deleteBikeMaintenanceReminders(11L);
        verify(memberRepository).delete(jane);
    }

    // ---- board role ----

    @Test
    void assigning_a_board_role_demotes_the_previous_holder() {
        final BoardRole role = BoardRole.values()[0];
        final Member previous = member(2L, "john@example.com");
        previous.setBoardRole(role);
        when(memberRepository.findByBoardRoleAndIdNot(role, 1L)).thenReturn(List.of(previous));

        service.setBoardRole(1L, role);

        assertThat(jane.getBoardRole()).isEqualTo(role);
        assertThat(previous.getBoardRole()).isNull();
        verify(memberRepository).save(previous);
    }

    @Test
    void clearing_a_board_role_leaves_the_others_alone() {
        jane.setBoardRole(BoardRole.values()[0]);

        service.setBoardRole(1L, null);

        assertThat(jane.getBoardRole()).isNull();
        verify(memberRepository, never()).findByBoardRoleAndIdNot(any(), any());
    }

    // ---- passcode ----

    @Test
    void should_change_the_passcode() {
        jane.setPassword("current-hash");
        when(passwordEncoder.matches("123456", "current-hash")).thenReturn(true);
        when(passwordEncoder.matches("654321", "current-hash")).thenReturn(false);
        when(passwordEncoder.encode("654321")).thenReturn("new-hash");

        assertThat(service.changePasscode(EMAIL, "123456", "654321")).isTrue();
        assertThat(jane.getPassword()).isEqualTo("new-hash");
        verify(memberRepository).save(jane);
    }

    @Test
    void should_refuse_a_wrong_current_passcode() {
        assertErrorCode("bad_credentials", () -> service.changePasscode(EMAIL, "123456", "654321"));

        jane.setPassword("current-hash");
        assertErrorCode("bad_credentials", () -> service.changePasscode(EMAIL, "000000", "654321"));
        verify(memberRepository, never()).save(any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "12345", "1234567", "12345a", " 123456"})
    void should_refuse_a_new_passcode_that_is_not_six_digits(String newPasscode) {
        jane.setPassword("current-hash");
        when(passwordEncoder.matches("123456", "current-hash")).thenReturn(true);

        assertErrorCode("invalid_passcode", () -> service.changePasscode(EMAIL, "123456", newPasscode));
        verify(memberRepository, never()).save(any());
    }

    @Test
    void should_refuse_the_same_passcode() {
        jane.setPassword("current-hash");
        when(passwordEncoder.matches("123456", "current-hash")).thenReturn(true);

        assertErrorCode("same_passcode", () -> service.changePasscode(EMAIL, "123456", "123456"));
    }

    // ---- membership fees ----

    @Test
    void should_add_a_membership_fee() {
        final MembershipFee fee = service.addMembershipFee(1L, 2026, 50f, true);

        assertThat(fee.getMember()).isSameAs(jane);
        assertThat(fee.getYear()).isEqualTo(2026);
        assertThat(fee.getAmount()).isEqualTo(50f);
        assertThat(fee.isPaid()).isTrue();
    }

    @Test
    void should_refuse_a_second_fee_for_the_same_year() {
        when(membershipFeeRepository.findByMemberIdAndYear(1L, 2026)).thenReturn(Optional.of(new MembershipFee()));

        assertErrorCode("membership_fee_already_exists", () -> service.addMembershipFee(1L, 2026, 50f, true));
        verify(membershipFeeRepository, never()).save(any());
    }

    @Test
    void should_refuse_an_unknown_fee() {
        assertErrorCode("membership_fee_not_found", () -> service.updateMembershipFee(404L, 2026, 50f, true));
        assertErrorCode("membership_fee_not_found", () -> service.deleteMembershipFee(404L));
    }

}
