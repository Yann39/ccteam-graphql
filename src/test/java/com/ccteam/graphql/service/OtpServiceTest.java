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

import com.ccteam.graphql.config.DateTimeUtils;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.service.OtpService.OtpStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OtpServiceTest {

    @Mock
    private MemberRepository memberRepository;
    @InjectMocks
    private OtpService otpService;

    private final Member jane = member(1L, "jane@example.com");

    @Test
    void should_issue_an_otp_with_new_attempts() {
        otpService.issue(jane);

        assertThat(jane.getOtp()).matches("\\d{6}");
        assertThat(jane.getOtpDate()).isNotNull();
        final InOrder order = inOrder(memberRepository);
        order.verify(memberRepository).save(jane);
        order.verify(memberRepository).resetOtpAttempts(1L);
    }

    @Test
    void should_issue_an_otp_to_a_member_not_created_yet() {
        final Member john = new Member();

        otpService.issue(john);

        verify(memberRepository).save(john);
        verify(memberRepository, never()).resetOtpAttempts(anyLong());
    }

    @Test
    void should_accept_the_right_otp_several_times_until_it_is_consumed() {
        otp(9);
        when(memberRepository.countOtpAttempt(1L, 5)).thenReturn(1);

        assertThat(otpService.check(jane, "000042")).isEqualTo(OtpStatus.VALID);
        assertThat(otpService.check(jane, "000042")).isEqualTo(OtpStatus.VALID);
        otpService.consume(jane);
        assertThat(otpService.check(jane, "000042")).isEqualTo(OtpStatus.EXPIRED);
    }

    @Test
    void should_count_a_wrong_attempt() {
        otp(1);
        when(memberRepository.countOtpAttempt(1L, 5)).thenReturn(1);

        assertThat(otpService.check(jane, "000043")).isEqualTo(OtpStatus.WRONG);
        assertThat(otpService.check(jane, null)).isEqualTo(OtpStatus.WRONG);

        verify(memberRepository, never()).resetOtpAttempts(anyLong());
    }

    @Test
    void should_refuse_even_the_right_otp_after_too_many_attempts() {
        otp(1);
        when(memberRepository.countOtpAttempt(1L, 5)).thenReturn(0);

        assertThat(otpService.check(jane, "000042")).isEqualTo(OtpStatus.TOO_MANY_ATTEMPTS);

        verify(memberRepository, never()).resetOtpAttempts(anyLong());
    }

    @Test
    void should_refuse_an_expired_otp_without_counting_the_attempt() {
        otp(11);

        assertThat(otpService.check(jane, "000042")).isEqualTo(OtpStatus.EXPIRED);

        verifyNoInteractions(memberRepository);
    }

    @Test
    void should_wait_before_the_next_otp() {
        assertThat(otpService.secondsBeforeNextOtp(jane)).isZero();
        otp(0);
        assertThat(otpService.secondsBeforeNextOtp(jane)).isBetween(1L, 60L);
        otp(2);
        assertThat(otpService.secondsBeforeNextOtp(jane)).isZero();
    }

    private void otp(long ageMinutes) {
        jane.setOtp("000042");
        jane.setOtpDate(DateTimeUtils.nowUtc().minusMinutes(ageMinutes));
    }

}
