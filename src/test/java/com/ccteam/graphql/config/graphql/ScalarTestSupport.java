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

import graphql.GraphQLContext;
import graphql.execution.CoercedVariables;
import graphql.language.Value;
import graphql.schema.Coercing;
import graphql.schema.idl.RuntimeWiring;
import org.springframework.graphql.execution.RuntimeWiringConfigurer;

import java.util.Locale;

/**
 * Calls the coercing of a scalar as the GraphQL engine does.
 */
record ScalarTestSupport(Coercing<?, ?> coercing) {

    static ScalarTestSupport of(RuntimeWiringConfigurer configurer, String scalarName) {
        final RuntimeWiring.Builder builder = RuntimeWiring.newRuntimeWiring();
        configurer.configure(builder);
        return new ScalarTestSupport(builder.build().getScalars().get(scalarName).getCoercing());
    }

    Object serialize(Object value) {
        return coercing.serialize(value, GraphQLContext.getDefault(), Locale.ROOT);
    }

    Object parseValue(Object value) {
        return coercing.parseValue(value, GraphQLContext.getDefault(), Locale.ROOT);
    }

    Object parseLiteral(Value<?> value) {
        return coercing.parseLiteral(value, CoercedVariables.emptyVariables(), GraphQLContext.getDefault(), Locale.ROOT);
    }

}
