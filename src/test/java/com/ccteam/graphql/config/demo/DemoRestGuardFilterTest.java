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

package com.ccteam.graphql.config.demo;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class DemoRestGuardFilterTest {

    private static final String CONTEXT_PATH = "/ccteam-gql";

    private final DemoRestGuardFilter filter = new DemoRestGuardFilter();
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final MockFilterChain chain = new MockFilterChain();

    @ParameterizedTest
    @ValueSource(strings = {"/rest/authenticate", "/rest/preRegister", "/rest/uploadAvatar", "/rest/demoLogin/other",
            "/requestDeleteAccount", "/requestDeleteAccountOtp"})
    void should_refuse_the_endpoints_that_write(String path) throws Exception {
        filter.doFilterInternal(request(path), response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/rest/demoLogin", "/graphql", "/avatars/1", "/livez"})
    void should_let_the_others_through(String path) throws Exception {
        filter.doFilterInternal(request(path), response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    private static MockHttpServletRequest request(String path) {
        final MockHttpServletRequest request = new MockHttpServletRequest("POST", CONTEXT_PATH + path);
        request.setContextPath(CONTEXT_PATH);
        return request;
    }

}
