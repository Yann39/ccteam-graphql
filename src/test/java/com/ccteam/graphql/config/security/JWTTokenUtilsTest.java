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

import com.auth0.jwt.exceptions.JWTDecodeException;
import com.auth0.jwt.exceptions.SignatureVerificationException;
import com.auth0.jwt.exceptions.TokenExpiredException;
import com.ccteam.graphql.entities.Member;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JWTTokenUtilsTest {

    private static final String EMAIL = "jane@example.com";

    private final JWTTokenUtils utils = utils("test-secret", 60_000);

    @Test
    void should_decode_the_token_it_generates() {
        final JWTTokenPayload payload = utils.decodeToken("Bearer " + utils.generateToken(EMAIL, "ROLE_ADMIN"));

        assertThat(payload.getEmail()).isEqualTo(EMAIL);
        assertThat(payload.getRole()).isEqualTo(Member.Role.ROLE_ADMIN);
    }

    @Test
    void should_reject_an_expired_token() {
        final String token = "Bearer " + utils("test-secret", -60_000).generateToken(EMAIL, "ROLE_USER");

        assertThatThrownBy(() -> utils.decodeToken(token)).isInstanceOf(TokenExpiredException.class);
    }

    @Test
    void should_reject_a_token_signed_with_another_secret() {
        final String token = "Bearer " + utils("other-secret", 60_000).generateToken(EMAIL, "ROLE_ADMIN");

        assertThatThrownBy(() -> utils.decodeToken(token)).isInstanceOf(SignatureVerificationException.class);
    }

    @Test
    void should_reject_a_malformed_token() {
        assertThatThrownBy(() -> utils.decodeToken("Bearer not-a-token")).isInstanceOf(JWTDecodeException.class);
    }

    private static JWTTokenUtils utils(String secret, long expirationTime) {
        final JWTTokenProperties properties = new JWTTokenProperties();
        properties.setSecret(secret);
        properties.setExpirationTime(expirationTime);
        return new JWTTokenUtils(properties);
    }

}
