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

import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.AlgorithmMismatchException;
import com.auth0.jwt.exceptions.JWTDecodeException;
import com.auth0.jwt.exceptions.SignatureVerificationException;
import com.auth0.jwt.exceptions.TokenExpiredException;
import com.ccteam.graphql.entities.Member;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JWTAuthorizationFilterTest {

    private static final String HEADER = "Bearer token";

    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JWTTokenUtils jwtTokenUtils;

    private JWTAuthorizationFilter filter;

    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/graphql");
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain chain = new MockFilterChain();

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        filter = new JWTAuthorizationFilter(authenticationManager, jwtTokenUtils);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void should_authenticate_the_member_of_a_valid_token() throws Exception {
        request.addHeader("Authorization", HEADER);
        when(jwtTokenUtils.decodeToken(HEADER))
                .thenReturn(new JWTTokenPayload("jane@example.com", Member.Role.ROLE_MEMBER));

        filter.doFilterInternal(request, response, chain);

        final Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication.getName()).isEqualTo("jane@example.com");
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_MEMBER");
        assertThat(chain.getRequest()).isSameAs(request);
    }

    @Test
    void should_not_authenticate_a_token_without_role() throws Exception {
        request.addHeader("Authorization", HEADER);
        when(jwtTokenUtils.decodeToken(HEADER)).thenReturn(new JWTTokenPayload("jane@example.com", null));

        filter.doFilterInternal(request, response, chain);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void should_flag_an_expired_token() throws Exception {
        request.addHeader("Authorization", HEADER);
        when(jwtTokenUtils.decodeToken(HEADER)).thenThrow(new TokenExpiredException("expired", Instant.EPOCH));

        filter.doFilterInternal(request, response, chain);

        assertRefused("token_expired", 401);
    }

    @Test
    void should_flag_a_malformed_token() throws Exception {
        request.addHeader("Authorization", HEADER);
        when(jwtTokenUtils.decodeToken(HEADER)).thenThrow(new JWTDecodeException("malformed"));

        filter.doFilterInternal(request, response, chain);

        assertRefused("wrong_token_format", 400);
    }

    @Test
    void should_flag_a_token_with_a_wrong_signature() throws Exception {
        request.addHeader("Authorization", HEADER);
        when(jwtTokenUtils.decodeToken(HEADER))
                .thenThrow(new SignatureVerificationException(Algorithm.HMAC512("secret")));

        filter.doFilterInternal(request, response, chain);

        assertRefused("wrong_token_format", 400);
    }

    @Test
    void should_flag_a_token_signed_with_another_algorithm() throws Exception {
        request.addHeader("Authorization", HEADER);
        when(jwtTokenUtils.decodeToken(HEADER)).thenThrow(new AlgorithmMismatchException("mismatch"));

        filter.doFilterInternal(request, response, chain);

        assertRefused("wrong_token_format", 400);
    }

    @Test
    void should_flag_a_missing_bearer_token() throws Exception {
        request.addHeader("Authorization", "Basic amFuZTpwYXNz");

        filter.doFilterInternal(request, response, chain);

        assertRefused("no_token", 400);
        verifyNoInteractions(jwtTokenUtils);
    }

    @Test
    void should_not_pass_options_requests_down_the_chain() throws Exception {
        request.setMethod("OPTIONS");

        filter.doFilterInternal(request, response, chain);

        assertThat(chain.getRequest()).isNull();
    }

    private void assertRefused(String attribute, int status) {
        assertThat(request.getAttribute(attribute)).isNotNull();
        assertThat(response.getStatus()).isEqualTo(status);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        // the chain goes on, the authentication entry point builds the response
        assertThat(chain.getRequest()).isSameAs(request);
    }

}
