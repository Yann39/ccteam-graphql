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

package com.ccteam.graphql.config;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Utility class for date and time operations.
 *
 * @author yann39
 * @since 1.3.2
 */
public final class DateTimeUtils {

    public static final ZoneId UTC = ZoneOffset.UTC;
    public static final ZoneId EUROPE_PARIS = ZoneId.of("Europe/Paris");

    private DateTimeUtils() {
    }

    public static LocalDateTime nowUtc() {
        return LocalDateTime.now(UTC);
    }

    public static LocalDateTime parseEuropeParis(String value) {
        return parisToUtc(LocalDateTime.parse(value));
    }

    public static LocalDateTime parisToUtc(LocalDateTime value) {
        return value.atZone(EUROPE_PARIS).toInstant().atZone(UTC).toLocalDateTime();
    }

    public static LocalDateTime utcToParis(LocalDateTime value) {
        return value.atZone(UTC).withZoneSameInstant(EUROPE_PARIS).toLocalDateTime();
    }
}

