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

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.InsufficientAuthenticationException;

import static org.assertj.core.api.Assertions.assertThat;

class JWTAuthenticationEntryPointTest {

    private final JWTAuthenticationEntryPoint entryPoint = new JWTAuthenticationEntryPoint();
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @ParameterizedTest
    @CsvSource({"token_expired, 401", "wrong_token_format, 400", "no_token, 400", "bad_credentials, 403"})
    void should_return_the_reason_as_a_graphql_error(String reason, int status) throws Exception {
        request.setAttribute(reason, "detail");

        assertGraphQLError(reason, status);
    }

    @Test
    void should_return_an_internal_error_without_known_reason() throws Exception {
        assertGraphQLError("internal_error", 500);
    }

    private void assertGraphQLError(String code, int status) throws Exception {
        entryPoint.commence(request, response, new InsufficientAuthenticationException("Not authenticated"));

        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(response.getContentType()).startsWith("application/json");
        final DocumentContext json = JsonPath.parse(response.getContentAsString());
        assertThat(json.<String>read("$.errors[0].extensions.errorCode")).isEqualTo(code);
        assertThat(json.<String>read("$.errors[0].message")).isEqualTo("Not authenticated");
        assertThat(json.<Object>read("$.data")).isNull();
    }

}
