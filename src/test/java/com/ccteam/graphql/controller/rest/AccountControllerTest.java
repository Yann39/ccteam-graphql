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
import com.ccteam.graphql.model.CheckAccountRequest;
import com.ccteam.graphql.model.CompleteRegistrationRequest;
import com.ccteam.graphql.model.ConfirmEmailRequest;
import com.ccteam.graphql.model.ForgotPasswordRequest;
import com.ccteam.graphql.model.PreRegisterRequest;
import com.ccteam.graphql.model.ResendOtpRequest;
import com.ccteam.graphql.model.VerifyDeviceRequest;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.service.MailService;
import com.ccteam.graphql.service.OtpService;
import com.ccteam.graphql.service.TrustedDeviceService;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountControllerTest {

    private static final String EMAIL = "jane@example.com";
    private static final String UNKNOWN = "unknown@example.com";

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MailService mailService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TrustedDeviceService trustedDeviceService;
    private AccountController controller;

    private final Member jane = member(1L, EMAIL);

    @BeforeEach
    void setUp() {
        controller = new AccountController(memberRepository, mailService, passwordEncoder, trustedDeviceService,
                new OtpService(memberRepository));
        lenient().when(memberRepository.countOtpAttempt(1L, OtpService.OTP_MAX_ATTEMPTS)).thenReturn(1);
        lenient().when(memberRepository.findByEmailCustom(EMAIL)).thenReturn(Optional.of(jane));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void should_refuse_a_missing_email(String email) {
        assertStatus(HttpStatus.BAD_REQUEST, controller.checkAccount(new CheckAccountRequest(email)));
        assertStatus(HttpStatus.BAD_REQUEST, controller.preRegister(new PreRegisterRequest("Jane", "Doe", email)));
        assertStatus(HttpStatus.BAD_REQUEST, controller.resendOtp(new ResendOtpRequest(email)));
        assertStatus(HttpStatus.BAD_REQUEST, controller.confirmEmail(new ConfirmEmailRequest(email, "000042")));
        assertStatus(HttpStatus.BAD_REQUEST,
                controller.verifyDevice(new VerifyDeviceRequest(email, "000042", "secret", null)));
        assertStatus(HttpStatus.BAD_REQUEST,
                controller.completeRegistration(new CompleteRegistrationRequest(email, "123456", "000042")));
        assertStatus(HttpStatus.BAD_REQUEST, controller.forgotPassword(new ForgotPasswordRequest(email)));
        verifyNoInteractions(memberRepository);
    }

    @Test
    void should_refuse_an_unknown_email() {
        assertStatus(HttpStatus.NOT_FOUND, controller.checkAccount(new CheckAccountRequest(UNKNOWN)));
        assertStatus(HttpStatus.NOT_FOUND, controller.resendOtp(new ResendOtpRequest(UNKNOWN)));
        assertStatus(HttpStatus.NOT_FOUND, controller.confirmEmail(new ConfirmEmailRequest(UNKNOWN, "000042")));
        assertStatus(HttpStatus.NOT_FOUND,
                controller.verifyDevice(new VerifyDeviceRequest(UNKNOWN, "000042", "secret", null)));
        assertStatus(HttpStatus.NOT_FOUND,
                controller.completeRegistration(new CompleteRegistrationRequest(UNKNOWN, "123456", "000042")));
        assertStatus(HttpStatus.NOT_FOUND, controller.forgotPassword(new ForgotPasswordRequest(UNKNOWN)));
        verify(memberRepository, never()).save(any());
    }

    // ---- checkAccount: the status tells the application which screen comes next ----

    @ParameterizedTest
    @CsvSource({"9, FOUND", "11, EXPECTATION_FAILED"})
    void check_account_with_a_pending_otp(long otpAgeMinutes, HttpStatus expected) {
        otp("000042", otpAgeMinutes);

        assertStatus(expected, controller.checkAccount(new CheckAccountRequest(EMAIL)));
    }

    @Test
    void check_account_once_the_email_is_verified() {
        jane.setVerified(true);
        assertStatus(HttpStatus.FORBIDDEN, controller.checkAccount(new CheckAccountRequest(EMAIL)));

        jane.setPassword("hash");
        assertStatus(HttpStatus.OK, controller.checkAccount(new CheckAccountRequest(EMAIL)));
    }

    // ---- preRegister ----

    @Test
    void should_pre_register_a_member() throws Exception {
        assertStatus(HttpStatus.CREATED, controller.preRegister(new PreRegisterRequest("John", "Doe", UNKNOWN)));

        final ArgumentCaptor<Member> captor = ArgumentCaptor.forClass(Member.class);
        verify(memberRepository).save(captor.capture());
        final Member created = captor.getValue();
        assertThat(created.getEmail()).isEqualTo(UNKNOWN);
        assertThat(created.getRole()).isEqualTo(Member.Role.ROLE_USER);
        assertThat(created.isVerified()).isFalse();
        assertThat(created.getOtp()).matches("\\d{6}");
        assertThat(created.getOtpDate()).isNotNull();
        verify(mailService).sendRegistrationEmail(created);
    }

    @Test
    void should_refuse_to_pre_register_with_an_email_already_used_or_without_name() {
        when(memberRepository.existsMemberByEmail(EMAIL)).thenReturn(true);

        assertStatus(HttpStatus.CONFLICT, controller.preRegister(new PreRegisterRequest("Jane", "Doe", EMAIL)));
        assertStatus(HttpStatus.BAD_REQUEST, controller.preRegister(new PreRegisterRequest("", "Doe", EMAIL)));
        assertStatus(HttpStatus.BAD_REQUEST, controller.preRegister(new PreRegisterRequest("Jane", null, EMAIL)));
        verify(memberRepository, never()).save(any());
    }

    @Test
    void should_report_an_email_that_could_not_be_sent() throws Exception {
        doThrow(new MessagingException("SMTP down")).when(mailService).sendRegistrationEmail(any());

        assertStatus(HttpStatus.MULTI_STATUS, controller.preRegister(new PreRegisterRequest("John", "Doe", UNKNOWN)));
        assertStatus(HttpStatus.MULTI_STATUS, controller.resendOtp(new ResendOtpRequest(EMAIL)));
    }

    // ---- resendOtp ----

    @Test
    void should_resend_a_new_otp_after_the_cooldown() throws Exception {
        otp("old", 2);

        assertStatus(HttpStatus.OK, controller.resendOtp(new ResendOtpRequest(EMAIL)));

        assertThat(jane.getOtp()).matches("\\d{6}");
        assertThat(jane.getOtpDate()).isAfter(DateTimeUtils.nowUtc().minusMinutes(1));
        verify(mailService).sendRegistrationEmail(jane);
    }

    @Test
    void should_refuse_to_resend_an_otp_during_the_cooldown() {
        otp("000042", 0);

        final ResponseEntity<Object> response = controller.resendOtp(new ResendOtpRequest(EMAIL));

        assertStatus(HttpStatus.TOO_MANY_REQUESTS, response);
        assertThat((Long) ((Map<?, ?>) response.getBody()).get("secondsLeft")).isBetween(1L, 60L);
        assertThat(jane.getOtp()).isEqualTo("000042");
        verifyNoInteractions(mailService);
    }

    // ---- confirmEmail ----

    @Test
    void should_confirm_the_email_and_keep_the_otp_to_complete_the_registration() {
        otp("000042", 9);

        assertStatus(HttpStatus.ACCEPTED, controller.confirmEmail(new ConfirmEmailRequest(EMAIL, "000042")));

        assertThat(jane.isVerified()).isTrue();
        assertThat(jane.getOtp()).isEqualTo("000042");
        verify(memberRepository).save(jane);
    }

    @Test
    void should_refuse_to_confirm_the_email_with_a_bad_otp() {
        assertStatus(HttpStatus.BAD_REQUEST, controller.confirmEmail(new ConfirmEmailRequest(EMAIL, "")));
        // no OTP requested
        assertStatus(HttpStatus.NOT_ACCEPTABLE, controller.confirmEmail(new ConfirmEmailRequest(EMAIL, "000042")));
        otp("000042", 11);
        assertStatus(HttpStatus.NOT_ACCEPTABLE, controller.confirmEmail(new ConfirmEmailRequest(EMAIL, "000042")));
        otp("000042", 1);
        assertStatus(HttpStatus.UNAUTHORIZED, controller.confirmEmail(new ConfirmEmailRequest(EMAIL, "000043")));

        assertThat(jane.isVerified()).isFalse();
        verify(memberRepository, never()).save(any());
    }

    // ---- verifyDevice ----

    @Test
    void should_trust_the_device_and_consume_the_otp() {
        otp("000042", 9);

        assertStatus(HttpStatus.OK, controller.verifyDevice(new VerifyDeviceRequest(EMAIL, "000042", "secret", "Phone")));

        assertThat(jane.getOtp()).isNull();
        verify(memberRepository).save(jane);
        verify(trustedDeviceService).trustDevice(1L, "secret", "Phone");
    }

    @Test
    void should_refuse_to_trust_a_device_with_a_bad_otp() {
        otp("000042", 1);
        assertStatus(HttpStatus.UNAUTHORIZED,
                controller.verifyDevice(new VerifyDeviceRequest(EMAIL, "000043", "secret", null)));
        assertStatus(HttpStatus.BAD_REQUEST,
                controller.verifyDevice(new VerifyDeviceRequest(EMAIL, "000042", "", null)));
        otp("000042", 11);
        assertStatus(HttpStatus.NOT_ACCEPTABLE,
                controller.verifyDevice(new VerifyDeviceRequest(EMAIL, "000042", "secret", null)));

        verifyNoInteractions(trustedDeviceService);
    }

    // ---- completeRegistration, forgotPassword ----

    @Test
    void should_complete_the_registration_with_a_hashed_password_and_consume_the_otp() {
        jane.setVerified(true);
        otp("000042", 9);
        when(passwordEncoder.encode("123456")).thenReturn("hash");

        assertStatus(HttpStatus.OK,
                controller.completeRegistration(new CompleteRegistrationRequest(EMAIL, "123456", "000042")));

        assertThat(jane.getPassword()).isEqualTo("hash");
        assertThat(jane.getRole()).isEqualTo(Member.Role.ROLE_USER);
        assertThat(jane.getOtp()).isNull();
        assertThat(jane.getOtpDate()).isNull();
        verify(memberRepository).save(jane);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void should_never_replace_an_existing_password(boolean verified) {
        jane.setVerified(verified);
        jane.setPassword("hash");
        jane.setRole(Member.Role.ROLE_ADMIN);

        assertStatus(HttpStatus.CONFLICT,
                controller.completeRegistration(new CompleteRegistrationRequest(EMAIL, "000000", "000042")));

        assertThat(jane.getPassword()).isEqualTo("hash");
        assertThat(jane.getRole()).isEqualTo(Member.Role.ROLE_ADMIN);
        verify(memberRepository, never()).save(any());
    }

    @Test
    void should_refuse_to_complete_the_registration_before_the_email_is_confirmed() {
        otp("000042", 1);

        assertStatus(HttpStatus.FORBIDDEN,
                controller.completeRegistration(new CompleteRegistrationRequest(EMAIL, "000000", "000042")));

        assertThat(jane.getPassword()).isNull();
        verify(memberRepository, never()).save(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void should_refuse_to_complete_the_registration_without_password(String password) {
        assertStatus(HttpStatus.BAD_REQUEST,
                controller.completeRegistration(new CompleteRegistrationRequest(EMAIL, password, "000042")));

        verifyNoInteractions(memberRepository);
    }

    @Test
    void should_refuse_to_complete_the_registration_with_a_bad_otp() {
        jane.setVerified(true);
        // no OTP requested
        assertStatus(HttpStatus.NOT_ACCEPTABLE, completeRegistration("000042"));
        otp("000042", 11);
        assertStatus(HttpStatus.NOT_ACCEPTABLE, completeRegistration("000042"));
        otp("000042", 1);
        assertStatus(HttpStatus.UNAUTHORIZED, completeRegistration("000043"));
        assertStatus(HttpStatus.BAD_REQUEST, completeRegistration(""));
        assertStatus(HttpStatus.BAD_REQUEST, completeRegistration(null));

        assertThat(jane.getPassword()).isNull();
        verify(memberRepository, never()).save(any());
    }

    @Test
    void should_refuse_even_the_right_otp_after_too_many_attempts() {
        otp("000042", 1);
        when(memberRepository.countOtpAttempt(1L, OtpService.OTP_MAX_ATTEMPTS)).thenReturn(0);

        assertStatus(HttpStatus.TOO_MANY_REQUESTS, controller.confirmEmail(new ConfirmEmailRequest(EMAIL, "000042")));
        assertStatus(HttpStatus.TOO_MANY_REQUESTS,
                controller.verifyDevice(new VerifyDeviceRequest(EMAIL, "000042", "secret", null)));
        jane.setVerified(true);
        assertStatus(HttpStatus.TOO_MANY_REQUESTS, completeRegistration("000042"));

        assertThat(jane.getPassword()).isNull();
        verify(memberRepository, never()).save(any());
        verifyNoInteractions(trustedDeviceService);
    }

    @Test
    void should_not_generate_an_otp_for_a_forgotten_password_during_the_cooldown() {
        otp("000042", 0);

        assertStatus(HttpStatus.TOO_MANY_REQUESTS, controller.forgotPassword(new ForgotPasswordRequest(EMAIL)));

        assertThat(jane.getOtp()).isEqualTo("000042");
        verifyNoInteractions(mailService);
    }

    @Test
    void should_generate_an_otp_for_a_forgotten_password() throws Exception {
        assertStatus(HttpStatus.OK, controller.forgotPassword(new ForgotPasswordRequest(EMAIL)));

        assertThat(jane.getOtp()).matches("\\d{6}");
        verify(memberRepository).save(jane);
        verify(mailService).sendForgotPasswordEmail(EMAIL);
    }

    private ResponseEntity<HttpStatus> completeRegistration(String otp) {
        return controller.completeRegistration(new CompleteRegistrationRequest(EMAIL, "123456", otp));
    }

    private void otp(String otp, long ageMinutes) {
        jane.setOtp(otp);
        jane.setOtpDate(DateTimeUtils.nowUtc().minusMinutes(ageMinutes));
    }

    private static void assertStatus(HttpStatus expected, ResponseEntity<?> response) {
        assertThat(response.getStatusCode()).isEqualTo(expected);
    }

}
