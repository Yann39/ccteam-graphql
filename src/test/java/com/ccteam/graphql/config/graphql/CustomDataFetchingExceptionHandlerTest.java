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

import graphql.GraphQLError;
import graphql.execution.ExecutionStepInfo;
import graphql.execution.ResultPath;
import graphql.language.Field;
import graphql.language.SourceLocation;
import graphql.schema.DataFetchingEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomDataFetchingExceptionHandlerTest {

    private final CustomDataFetchingExceptionHandler handler = new CustomDataFetchingExceptionHandler();

    @Test
    void should_expose_the_code_of_business_errors() {
        final GraphQLError error = handler.resolveToSingleError(
                new CustomGraphQLException("event_not_found", "No such event"), environment());

        assertThat(error.getMessage()).isEqualTo("No such event");
        assertThat(error.getExtensions()).containsEntry("errorCode", "event_not_found");
    }

    @Test
    void should_expose_denied_access_with_its_own_code() {
        final GraphQLError error = handler.resolveToSingleError(new AccessDeniedException("Denied"), environment());

        assertThat(error.getMessage()).isEqualTo("Denied");
        assertThat(error.getExtensions()).containsEntry("errorCode", "access_denied");
    }

    @Test
    void should_leave_unexpected_errors_to_the_default_handling() {
        assertThat(handler.resolveToSingleError(new IllegalStateException("internal detail"),
                mock(DataFetchingEnvironment.class))).isNull();
    }

    private static DataFetchingEnvironment environment() {
        final ExecutionStepInfo stepInfo = mock(ExecutionStepInfo.class);
        when(stepInfo.getPath()).thenReturn(ResultPath.rootPath());
        final DataFetchingEnvironment environment = mock(DataFetchingEnvironment.class);
        when(environment.getExecutionStepInfo()).thenReturn(stepInfo);
        when(environment.getField()).thenReturn(
                Field.newField("getEventById").sourceLocation(new SourceLocation(1, 1)).build());
        return environment;
    }

}
