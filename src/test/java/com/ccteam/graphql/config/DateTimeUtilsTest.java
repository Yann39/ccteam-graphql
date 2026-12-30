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

package com.ccteam.graphql.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class DateTimeUtilsTest {

    @ParameterizedTest
    @CsvSource({
            "2026-01-15T09:00, 2026-01-15T08:00",
            "2026-07-15T09:00, 2026-07-15T07:00",
            // the day changes
            "2026-07-15T01:30, 2026-07-14T23:30"
    })
    void should_convert_between_paris_and_utc(LocalDateTime paris, LocalDateTime utc) {
        assertThat(DateTimeUtils.parisToUtc(paris)).isEqualTo(utc);
        assertThat(DateTimeUtils.utcToParis(utc)).isEqualTo(paris);
    }

    @Test
    void should_apply_daylight_saving_time_change() {
        // on 2026-03-29 the clocks go from 02:00 to 03:00, at 01:00 UTC
        assertThat(DateTimeUtils.utcToParis(LocalDateTime.parse("2026-03-29T00:59"))).isEqualTo("2026-03-29T01:59");
        assertThat(DateTimeUtils.utcToParis(LocalDateTime.parse("2026-03-29T01:00"))).isEqualTo("2026-03-29T03:00");
    }

}
