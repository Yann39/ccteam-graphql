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

package com.ccteam.graphql.service;

import com.ccteam.graphql.config.DateTimeUtils;
import com.ccteam.graphql.entities.Member;
import com.ccteam.graphql.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Issues and checks the one-time passwords sent by e-mail to the members.
 * <p>
 * A member has a single current OTP, whatever it was requested for (registration, new device, account deletion). As it
 * only has 6 digits, every check has to go through {@link #check(Member, String)}, which limits the number of attempts,
 * and every new OTP has to respect {@link #secondsBeforeNextOtp(Member)}, as it gives new attempts.
 *
 * @author yann39
 * @since 2.0.0
 */
@Service
@Slf4j
public class OtpService {

    public static final int OTP_RESEND_COOLDOWN_SECONDS = 60;
    public static final int OTP_VALIDITY_MINUTES = 10;
    public static final int OTP_MAX_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final MemberRepository memberRepository;

    public OtpService(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    /**
     * Result of the check of an OTP.
     */
    public enum OtpStatus {
        VALID,
        WRONG,
        EXPIRED,
        TOO_MANY_ATTEMPTS
    }

    /**
     * Get the time to wait before a new OTP can be issued for the specified member.
     *
     * @param member The member
     * @return The number of seconds left, 0 if a new OTP can be issued now
     */
    public long secondsBeforeNextOtp(Member member) {
        if (member.getOtpDate() == null) {
            return 0;
        }
        // both in UTC, no daylight saving time change in between
        final long elapsedSeconds = Duration.between(member.getOtpDate(), DateTimeUtils.nowUtc()).getSeconds();
        return Math.max(0, OTP_RESEND_COOLDOWN_SECONDS - elapsedSeconds);
    }

    /**
     * Generate a new 6-digits OTP for the specified member, replacing any previous one, and save the member.
     *
     * @param member The member, which may not exist in the database yet
     */
    public void issue(Member member) {
        final boolean existing = member.getId() != null;
        member.setOtp(String.format("%06d", SECURE_RANDOM.nextInt(1_000_000)));
        member.setOtpDate(DateTimeUtils.nowUtc());
        memberRepository.save(member);
        if (existing) {
            memberRepository.resetOtpAttempts(member.getId());
        }
    }

    /**
     * Check the specified OTP against the current one of the member. The OTP remains usable after a successful check,
     * until {@link #consume(Member)} is called.
     *
     * @param member The member
     * @param otp    The OTP to check
     * @return The result of the check
     */
    public OtpStatus check(Member member, String otp) {
        final LocalDateTime now = DateTimeUtils.nowUtc();
        if (member.getOtp() == null || member.getOtpDate() == null
                || member.getOtpDate().isBefore(now.minusMinutes(OTP_VALIDITY_MINUTES))) {
            log.info("OTP of {} has expired (otpDate = {}, now = {})", member.getEmail(), member.getOtpDate(), now);
            return OtpStatus.EXPIRED;
        }

        // count the attempt before comparing, in a single statement, so that parallel requests can't exceed the limit
        if (memberRepository.countOtpAttempt(member.getId(), OTP_MAX_ATTEMPTS) == 0) {
            log.warn("OTP of {} refused, too many attempts", member.getEmail());
            return OtpStatus.TOO_MANY_ATTEMPTS;
        }

        if (!member.getOtp().equals(otp)) {
            log.info("Specified OTP does not match the one of {}", member.getEmail());
            return OtpStatus.WRONG;
        }

        memberRepository.resetOtpAttempts(member.getId());
        return OtpStatus.VALID;
    }

    /**
     * Remove the current OTP of the specified member, so that it can't be used again. The member is not saved.
     *
     * @param member The member
     */
    public void consume(Member member) {
        member.setOtp(null);
        member.setOtpDate(null);
    }

}
