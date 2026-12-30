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

package com.ccteam.graphql.config.security;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class LockoutPolicyTest {

    @ParameterizedTest
    @CsvSource({"0, 0", "2, 0", "3, 1", "4, 1", "5, 5", "6, 5", "7, 15", "9, 15", "10, 60", "1000, 60"})
    void lockout_grows_with_failures(int failedAttempts, long expectedMinutes) {
        assertThat(LockoutPolicy.durationFor(failedAttempts)).isEqualTo(Duration.ofMinutes(expectedMinutes));
    }

    @ParameterizedTest
    @CsvSource({"0, 3", "1, 2", "2, 1", "3, 0", "10, 0"})
    void attempts_left_never_goes_below_zero(int failedAttempts, int expected) {
        assertThat(LockoutPolicy.attemptsLeftBeforeLockout(failedAttempts)).isEqualTo(expected);
    }

}
