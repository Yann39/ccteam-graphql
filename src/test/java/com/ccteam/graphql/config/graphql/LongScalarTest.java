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

import graphql.language.BooleanValue;
import graphql.language.IntValue;
import graphql.language.StringValue;
import graphql.schema.CoercingParseLiteralException;
import graphql.schema.CoercingParseValueException;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LongScalarTest {

    private static final long BEYOND_INT = 3_000_000_000L;

    private final ScalarTestSupport scalar = ScalarTestSupport.of(new LongScalar(), "Long");

    @Test
    void should_serialize_long() {
        assertThat(scalar.serialize(BEYOND_INT)).isEqualTo(BEYOND_INT);
    }

    @Test
    void should_parse_numbers_and_numeric_strings() {
        assertThat(scalar.parseValue(42)).isEqualTo(42L);
        assertThat(scalar.parseValue("3000000000")).isEqualTo(BEYOND_INT);
        assertThat(scalar.parseLiteral(new IntValue(BigInteger.valueOf(BEYOND_INT)))).isEqualTo(BEYOND_INT);
        assertThat(scalar.parseLiteral(new StringValue("42"))).isEqualTo(42L);
    }

    @Test
    void should_reject_other_values() {
        final StringValue textLiteral = new StringValue("abc");
        final BooleanValue booleanLiteral = new BooleanValue(true);

        assertThatThrownBy(() -> scalar.parseValue("abc")).isInstanceOf(CoercingParseValueException.class);
        assertThatThrownBy(() -> scalar.parseValue(true)).isInstanceOf(CoercingParseValueException.class);
        assertThatThrownBy(() -> scalar.parseLiteral(textLiteral)).isInstanceOf(CoercingParseLiteralException.class);
        assertThatThrownBy(() -> scalar.parseLiteral(booleanLiteral)).isInstanceOf(CoercingParseLiteralException.class);
    }

}
