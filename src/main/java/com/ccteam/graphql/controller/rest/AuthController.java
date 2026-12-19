/*
 * Copyright (c) 2024 by Yann39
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

import com.ccteam.graphql.config.security.*;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.repository.MemberRepository;
import com.ccteam.graphql.service.TrustedDeviceService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Optional;

/**
 * REST authentication controller.
 * <p>
 * Implements a per-account progressive lockout to mitigate brute-force attempts on the 6-digit passcode.
 * The thresholds and durations live in {@link LockoutPolicy} so the curve is documented and tweakable in
 * one place. The counter and {@code lockedUntil} timestamp are stored on the {@link Member} entity.
 *
 * @author yann39
 * @since 1.0.0
 */
@RestController
@Component
@Slf4j
public class AuthController {

    private final JWTTokenUtils jwtTokenUtils;
    private final AuthenticationManager authenticationManager;
    private final MemberRepository memberRepository;
    private final TrustedDeviceService trustedDeviceService;
    private final Clock clock;

    public AuthController(JWTTokenUtils jwtTokenUtils,
                          AuthenticationManager authenticationManager,
                          MemberRepository memberRepository,
                          TrustedDeviceService trustedDeviceService) {
        this.jwtTokenUtils = jwtTokenUtils;
        this.authenticationManager = authenticationManager;
        this.memberRepository = memberRepository;
        this.trustedDeviceService = trustedDeviceService;
        // the lockout end is a timestamp, stored in UTC like the others whatever the time zone of the server
        this.clock = Clock.systemUTC();
    }

    /**
     * Authenticate the user according to the specified email and password.
     * <p>
     * Outcomes:
     * <ul>
     *   <li><b>423 Locked</b> : account is currently in a lockout window, body carries the number of seconds
     *       left before unlock.</li>
     *   <li><b>401 Unauthorized</b> : wrong passcode (or unknown email), body carries {@code attemptsLeft} when
     *       known so the client can warn the user before the next lockout kicks in.</li>
     *   <li><b>500 Internal Server Error</b> : unexpected auth failure (anonymous token, etc.).
     *       Should not happen under normal usage but kept as a safety net.</li>
     *   <li><b>200 Ok</b> : authentication succeeded, JWT in body.</li>
     *   <li><b>428 Precondition Required</b> : device not trusted, e-mail verification required.</li>
     * </ul>
     *
     * @param userRequest e-mail address + passcode
     */
    @Transactional
    @PostMapping("/rest/authenticate")
    public ResponseEntity<Object> authenticate(@RequestBody JWTRequest userRequest) {
        log.info("Call to authenticate REST endpoint");

        // check if the account is currently locked, we do this before the Bcrypt comparison so a flood of
        // attempts can't keep the CPU busy hashing during a lockout
        final Optional<Member> memberOptional = memberRepository.findByEmailCustom(userRequest.getEmail());
        final Optional<ResponseEntity<Object>> lockoutResponse =
                checkLockout(memberOptional.orElse(null), userRequest.getEmail());
        if (lockoutResponse.isPresent()) {
            return lockoutResponse.get();
        }

        // verify the passcode via Spring Security's AuthenticationManager
        final Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(userRequest.getEmail(), userRequest.getPassword())
            );
        } catch (BadCredentialsException _) {
            return handleBadCredentials(memberOptional.orElse(null), userRequest.getEmail());
        }

        // success
        return handleSuccessfulAuthentication(authentication, memberOptional.orElse(null), userRequest);
    }

    /**
     * Check if the account is currently locked out.
     * <p>
     * If so, return a 423 Locked response with the number of seconds left in the lockout window.
     * Otherwise, return an empty optional.
     *
     * @param member the member entity (may be null)
     * @param email  the e-mail address used for logging
     * @return optional response entity
     */
    private Optional<ResponseEntity<Object>> checkLockout(Member member, String email) {
        if (member == null) {
            return Optional.empty();
        }

        final LocalDateTime lockedUntil = member.getLockedUntil();
        if (lockedUntil == null || !lockedUntil.isAfter(LocalDateTime.now(clock))) {
            return Optional.empty();
        }

        final long secondsLeft =
                Duration.between(
                        LocalDateTime.now(clock).atZone(clock.getZone()),
                        lockedUntil.atZone(clock.getZone())
                ).getSeconds();
        log.info("Authentication refused for {}, account locked for {} more seconds", email, secondsLeft);
        return Optional.of(ResponseEntity.status(HttpStatus.LOCKED)
                .body(AuthenticationErrorResponse.locked(Math.max(1L, secondsLeft))));
    }

    /**
     * Handle a failed authentication attempt.
     * <p>
     * Increment the failed login attempts counter and apply the progressive lockout policy if necessary.
     *
     * @param member the member entity (may be null)
     * @param email  the e-mail address used for logging
     * @return response entity with appropriate status and body
     */
    private ResponseEntity<Object> handleBadCredentials(Member member, String email) {
        if (member == null) {
            log.info("Authentication refused for unknown email {}", email);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        final int newCount = member.getFailedLoginAttempts() + 1;
        member.setFailedLoginAttempts(newCount);

        // apply the progressive lockout policy
        final Duration lockoutDuration = LockoutPolicy.durationFor(newCount);
        if (!lockoutDuration.isZero()) {
            final LocalDateTime until = LocalDateTime.now(clock).plus(lockoutDuration);
            member.setLockedUntil(until);
            memberRepository.save(member);
            log.info("Authentication failed for {}, {} consecutive failures, locked for {} seconds",
                    email, newCount, lockoutDuration.getSeconds());
            return ResponseEntity.status(HttpStatus.LOCKED)
                    .body(AuthenticationErrorResponse.locked(Math.max(1L, lockoutDuration.getSeconds())));
        }

        memberRepository.save(member);
        final int attemptsLeft = LockoutPolicy.attemptsLeftBeforeLockout(newCount);
        log.info("Authentication failed for {}, {} consecutive failures, {} attempts left before lockout",
                email, newCount, attemptsLeft);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(AuthenticationErrorResponse.badCredentials(attemptsLeft));
    }

    /**
     * Handle a successful authentication attempt.
     * <p>
     * Reset the failed login attempts counter, check for trusted device, and return a JWT token if all checks pass.
     *
     * @param authentication the authentication object
     * @param member         the member entity (may be null)
     * @param userRequest    the user request containing email and device secret
     * @return response entity with JWT token or appropriate status
     */
    private ResponseEntity<Object> handleSuccessfulAuthentication(
            Authentication authentication,
            Member member,
            JWTRequest userRequest) {
        if (authentication instanceof AnonymousAuthenticationToken || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }

        SecurityContextHolder.getContext().setAuthentication(authentication);
        final CustomUserDetails customUserDetails = (CustomUserDetails) authentication.getPrincipal();
        if (customUserDetails == null) {
            log.info("Authentication refused for unknown email {}", userRequest.getEmail());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        final String username = customUserDetails.getUsername();
        final String role = authentication.getAuthorities().iterator().next().toString();
        log.info("User {} authenticated with role {}", username, role);

        resetLockout(member);

        final Optional<ResponseEntity<Object>> deviceResponse =
                checkTrustedDevice(member, userRequest, username);
        if (deviceResponse.isPresent()) {
            return deviceResponse.get();
        }

        final String jwtToken = jwtTokenUtils.generateToken(username, role);
        return ResponseEntity.ok(jwtTokenUtilsResponse(jwtToken));
    }

    /**
     * Reset the failed login attempts counter and clear the lockout timestamp.
     *
     * @param member the member entity (may be null)
     */
    private void resetLockout(Member member) {
        if (member == null) {
            return;
        }

        if (member.getFailedLoginAttempts() != 0 || member.getLockedUntil() != null) {
            member.setFailedLoginAttempts(0);
            member.setLockedUntil(null);
            memberRepository.save(member);
        }
    }

    /**
     * Check if the device is trusted for the given member.
     * <p>
     * If the device is not trusted, return a 428 Precondition Required response indicating that e-mail verification is required.
     * Otherwise, touch the trusted device to update its last used timestamp and return an empty optional.
     *
     * @param member      the member entity (may be null)
     * @param userRequest the user request containing email and device secret
     * @param username    the username of the authenticated user
     * @return optional response entity
     */
    private Optional<ResponseEntity<Object>> checkTrustedDevice(
            Member member,
            JWTRequest userRequest,
            String username) {
        if (member == null) {
            return Optional.empty();
        }

        final long memberId = member.getId();
        if (!trustedDeviceService.memberHasAnyDevice(memberId)) {
            return Optional.empty();
        }
        if (!trustedDeviceService.isTrusted(memberId, userRequest.getDeviceSecret())) {
            log.info("Passcode OK for {} but device not trusted, e-mail verification required", username);
            return Optional.of(ResponseEntity.status(HttpStatus.PRECONDITION_REQUIRED)
                    .body(Collections.singletonMap("code", "device_verification_required")));
        }

        trustedDeviceService.touch(memberId, userRequest.getDeviceSecret());
        return Optional.empty();
    }

    /**
     * Create a JWT response object containing the token.
     *
     * @param jwtToken the JWT token
     * @return JWTResponse object
     */
    private JWTResponse jwtTokenUtilsResponse(String jwtToken) {
        return new JWTResponse(jwtToken);
    }
}
