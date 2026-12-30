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
import com.ccteam.graphql.config.security.AuthenticationErrorResponse;
import com.ccteam.graphql.config.security.CustomUserDetails;
import com.ccteam.graphql.config.security.JWTRequest;
import com.ccteam.graphql.config.security.JWTResponse;
import com.ccteam.graphql.config.security.JWTTokenUtils;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.service.TrustedDeviceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.ccteam.graphql.TestFixtures.member;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private static final String EMAIL = "jane@example.com";
    private static final JWTRequest REQUEST = new JWTRequest(EMAIL, "123456", "device-secret");

    @Mock
    private JWTTokenUtils jwtTokenUtils;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private TrustedDeviceService trustedDeviceService;
    @InjectMocks
    private AuthController controller;

    private final Member jane = member(1L, EMAIL);

    @BeforeEach
    void setUp() {
        lenient().when(memberRepository.findByEmailCustom(EMAIL)).thenReturn(Optional.of(jane));
        lenient().when(jwtTokenUtils.generateToken(EMAIL, "ROLE_MEMBER")).thenReturn("jwt");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void should_return_a_token_and_reset_the_failures() {
        goodPasscode();
        jane.setFailedLoginAttempts(4);
        jane.setLockedUntil(DateTimeUtils.nowUtc().minusMinutes(1));

        final ResponseEntity<Object> response = controller.authenticate(REQUEST);

        assertToken(response);
        assertThat(jane.getFailedLoginAttempts()).isZero();
        assertThat(jane.getLockedUntil()).isNull();
        verify(memberRepository).save(jane);
    }

    @Test
    void should_count_the_failures_before_the_lockout() {
        badPasscode();

        final ResponseEntity<Object> response = controller.authenticate(REQUEST);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(((AuthenticationErrorResponse) response.getBody()).getAttemptsLeft()).isEqualTo(2);
        assertThat(jane.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(jane.getLockedUntil()).isNull();
        verify(memberRepository).save(jane);
    }

    @Test
    void should_lock_the_account_on_the_third_failure() {
        badPasscode();
        jane.setFailedLoginAttempts(2);
        final LocalDateTime before = DateTimeUtils.nowUtc();

        final ResponseEntity<Object> response = controller.authenticate(REQUEST);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.LOCKED);
        assertThat(((AuthenticationErrorResponse) response.getBody()).getLockedUntilSeconds()).isEqualTo(60);
        assertThat(jane.getLockedUntil()).isBetween(before.plusMinutes(1), DateTimeUtils.nowUtc().plusMinutes(1));
        verify(memberRepository).save(jane);
    }

    @Test
    void should_refuse_a_locked_account_without_checking_the_passcode() {
        jane.setLockedUntil(DateTimeUtils.nowUtc().plusMinutes(5));

        final ResponseEntity<Object> response = controller.authenticate(REQUEST);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.LOCKED);
        assertThat(((AuthenticationErrorResponse) response.getBody()).getLockedUntilSeconds()).isBetween(1L, 300L);
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void should_refuse_an_unknown_email() {
        when(memberRepository.findByEmailCustom(EMAIL)).thenReturn(Optional.empty());
        badPasscode();

        final ResponseEntity<Object> response = controller.authenticate(REQUEST);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody()).isNull();
        verify(memberRepository, never()).save(any());
    }

    @Test
    void should_require_a_verification_on_an_untrusted_device() {
        goodPasscode();
        when(trustedDeviceService.memberHasAnyDevice(1L)).thenReturn(true);

        final ResponseEntity<Object> response = controller.authenticate(REQUEST);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PRECONDITION_REQUIRED);
        assertThat(response.getBody()).isEqualTo(Map.of("code", "device_verification_required"));
        verifyNoInteractions(jwtTokenUtils);
    }

    @Test
    void should_refresh_a_trusted_device() {
        goodPasscode();
        when(trustedDeviceService.memberHasAnyDevice(1L)).thenReturn(true);
        when(trustedDeviceService.isTrusted(1L, "device-secret")).thenReturn(true);

        assertToken(controller.authenticate(REQUEST));
        verify(trustedDeviceService).touch(1L, "device-secret");
    }

    private void goodPasscode() {
        when(authenticationManager.authenticate(any())).thenReturn(UsernamePasswordAuthenticationToken.authenticated(
                new CustomUserDetails(jane), null, List.of(jane.getRole())));
    }

    private void badPasscode() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));
    }

    private static void assertToken(ResponseEntity<Object> response) {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((JWTResponse) response.getBody()).getJwtToken()).isEqualTo("jwt");
    }

}
