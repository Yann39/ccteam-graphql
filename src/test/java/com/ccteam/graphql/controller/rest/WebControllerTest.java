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

import com.ccteam.graphql.config.DateTimeUtils;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.model.DeleteAccountRequest;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.service.MailService;
import com.ccteam.graphql.service.OtpService;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.ui.ExtendedModelMap;

import java.util.Map;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebControllerTest {

    private static final String EMAIL = "jane@example.com";

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MailService mailService;
    private WebController controller;

    private final Member jane = member(1L, EMAIL);

    @BeforeEach
    void setUp() {
        controller = new WebController(memberRepository, mailService, new OtpService(memberRepository));
        jane.setOtp("000042");
        jane.setOtpDate(DateTimeUtils.nowUtc().minusMinutes(2));
        lenient().when(memberRepository.countOtpAttempt(1L, OtpService.OTP_MAX_ATTEMPTS)).thenReturn(1);
        lenient().when(memberRepository.findByEmailCustom(EMAIL)).thenReturn(Optional.of(jane));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "-, 000042, missing_email",
            "unknown@example.com, 000042, member_not_found",
            "jane@example.com, 000043, invalid_otp",
            "jane@example.com, -, invalid_otp",
            "jane@example.com, 000042, success"
    })
    void should_show_the_result_of_a_deletion_request(String email, String otp, String expected) {
        final ExtendedModelMap model = new ExtendedModelMap();

        final String view = controller.requestDeleteAccountSubmit(new DeleteAccountRequest(email, "reason", otp), model);

        assertThat(view).isEqualTo("request-delete-account-result");
        assertThat(model.getAttribute("result")).isEqualTo(expected);
    }

    @Test
    void should_refuse_a_deletion_request_with_an_expired_or_blocked_otp() {
        jane.setOtpDate(DateTimeUtils.nowUtc().minusMinutes(11));
        assertThat(submit("000042")).isEqualTo("expired_otp");

        jane.setOtpDate(DateTimeUtils.nowUtc());
        when(memberRepository.countOtpAttempt(1L, OtpService.OTP_MAX_ATTEMPTS)).thenReturn(0);
        assertThat(submit("000042")).isEqualTo("expired_otp");

        // no OTP requested and none given
        jane.setOtp(null);
        assertThat(submit(null)).isEqualTo("expired_otp");
    }

    @Test
    void should_not_send_a_new_otp_during_the_cooldown() {
        jane.setOtpDate(DateTimeUtils.nowUtc());

        assertThat(requestOtp(EMAIL)).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);

        assertThat(jane.getOtp()).isEqualTo("000042");
        verifyNoInteractions(mailService);
    }

    @Test
    void should_send_a_new_otp() throws Exception {
        jane.setOtp(null);

        assertThat(requestOtp(EMAIL)).isEqualTo(HttpStatus.OK);

        assertThat(jane.getOtp()).matches("\\d{6}");
        verify(memberRepository).save(jane);
        verify(mailService).sendDeleteAccountRequestOtpEmail(jane);
    }

    @Test
    void should_report_why_no_otp_was_sent() throws Exception {
        doThrow(new MessagingException("SMTP down")).when(mailService).sendDeleteAccountRequestOtpEmail(jane);

        assertThat(requestOtp("")).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(requestOtp("unknown@example.com")).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(requestOtp(EMAIL)).isEqualTo(HttpStatus.MULTI_STATUS);
    }

    private Object submit(String otp) {
        final ExtendedModelMap model = new ExtendedModelMap();
        controller.requestDeleteAccountSubmit(new DeleteAccountRequest(EMAIL, "reason", otp), model);
        return model.getAttribute("result");
    }

    private Object requestOtp(String email) {
        return controller.requestDeleteAccountOtp(Map.of("email", email)).getStatusCode();
    }

}
