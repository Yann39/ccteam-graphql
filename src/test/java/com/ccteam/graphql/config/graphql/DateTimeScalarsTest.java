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

package com.ccteam.graphql.config.graphql;

import graphql.language.IntValue;
import graphql.language.StringValue;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import graphql.schema.CoercingSerializeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigInteger;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DateTimeScalarsTest {

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 7, 13, 8, 0);

    @Test
    void local_date_time_is_never_converted() {
        final ScalarTestSupport scalar = ScalarTestSupport.of(new DateTimeScalars(), "LocalDateTime");

        assertThat(scalar.serialize(DATE)).isEqualTo("2026-07-13 08:00:00");
        assertThat(scalar.parseValue("2026-07-13T08:00:00")).isEqualTo(DATE);
        assertThat(scalar.parseLiteral(new StringValue("2026-07-13T08:00:00"))).isEqualTo(DATE);
    }

    @Test
    void timestamp_is_converted_between_utc_and_paris() {
        final ScalarTestSupport scalar = ScalarTestSupport.of(new DateTimeScalars(), "Timestamp");

        assertThat(scalar.serialize(DATE)).isEqualTo("2026-07-13 10:00:00");
        assertThat(scalar.parseValue("2026-07-13T10:00:00")).isEqualTo(DATE);
        assertThat(scalar.parseLiteral(new StringValue("2026-07-13T10:00:00"))).isEqualTo(DATE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"LocalDateTime", "Timestamp"})
    void should_reject_invalid_values(String name) {
        final ScalarTestSupport scalar = ScalarTestSupport.of(new DateTimeScalars(), name);
        final StringValue invalidLiteral = new StringValue("13.07.2026");
        final IntValue intLiteral = new IntValue(BigInteger.ONE);

        assertThatThrownBy(() -> scalar.serialize("2026-07-13")).isInstanceOf(CoercingSerializeException.class);
        assertThatThrownBy(() -> scalar.parseValue("13.07.2026")).isInstanceOf(CoercingParseValueException.class);
        assertThatThrownBy(() -> scalar.parseValue(42)).isInstanceOf(CoercingParseValueException.class);
        assertThatThrownBy(() -> scalar.parseLiteral(invalidLiteral)).isInstanceOf(CoercingParseLiteralException.class);
        assertThatThrownBy(() -> scalar.parseLiteral(intLiteral)).isInstanceOf(CoercingParseLiteralException.class);
    }

}
