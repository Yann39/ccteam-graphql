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

import com.ccteam.graphql.config.security.JWTTokenPayload;
import com.ccteam.graphql.config.security.JWTTokenUtils;
import com.ccteam.graphql.entities.Member;
import graphql.ExecutionInput;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.http.HttpHeaders;
import reactor.core.publisher.Mono;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DemoReadOnlyInterceptorTest {

    private static final String QUERY = "query { getAllNews { id } }";
    private static final String MUTATION = "mutation { first: deleteNews(newsId: 1) { id } deleteBike(bikeId: 2) { id } }";

    @Mock
    private JWTTokenUtils jwtTokenUtils;
    @Mock
    private WebGraphQlRequest request;
    @Mock
    private WebGraphQlInterceptor.Chain chain;
    @Mock
    private WebGraphQlResponse executed;

    private final DemoProperties properties = new DemoProperties();
    private final HttpHeaders headers = new HttpHeaders();
    private DemoReadOnlyInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new DemoReadOnlyInterceptor(properties, jwtTokenUtils);
        when(request.getHeaders()).thenReturn(headers);
        when(request.toExecutionInput()).thenReturn(ExecutionInput.newExecutionInput(MUTATION).build());
        when(chain.next(request)).thenReturn(Mono.just(executed));
    }

    @Test
    void should_refuse_every_mutation_on_the_demo_instance() {
        properties.setEnabled(true);

        final WebGraphQlResponse response = intercept(MUTATION);

        verify(chain, never()).next(any());
        // null for each requested field, under its alias when it has one
        final Map<String, Object> data = response.getData();
        assertThat(data).containsOnlyKeys("first", "deleteBike").containsEntry("first", null);
        assertThat(response.getErrors()).singleElement()
                .satisfies(error -> assertThat(error.getExtensions()).containsEntry("errorCode", "demo_read_only"));
    }

    @Test
    void should_refuse_the_mutations_of_the_demo_account_on_any_instance() {
        authenticatedAs(Member.Role.ROLE_DEMO);

        assertThat(intercept(MUTATION).getErrors()).hasSize(1);
        verify(chain, never()).next(any());
    }

    @Test
    void should_refuse_a_mutation_hidden_behind_a_query() {
        properties.setEnabled(true);

        intercept("query A { getAllNews { id } } mutation B { deleteNews(newsId: 1) { id } }");

        verify(chain, never()).next(any());
    }

    @Test
    void should_execute_queries_on_the_demo_instance() {
        properties.setEnabled(true);

        assertThat(intercept(QUERY)).isSameAs(executed);
    }

    @Test
    void should_execute_the_mutations_of_the_other_members() {
        authenticatedAs(Member.Role.ROLE_ADMIN);

        assertThat(intercept(MUTATION)).isSameAs(executed);
    }

    @Test
    void should_leave_unparsable_documents_to_the_engine() {
        properties.setEnabled(true);

        assertThat(intercept("mutation {")).isSameAs(executed);
    }

    private void authenticatedAs(Member.Role role) {
        headers.set(HttpHeaders.AUTHORIZATION, "Bearer token");
        when(jwtTokenUtils.decodeToken("Bearer token")).thenReturn(new JWTTokenPayload("jane@example.com", role));
    }

    private WebGraphQlResponse intercept(String document) {
        when(request.getDocument()).thenReturn(document);
        return interceptor.intercept(request, chain).block();
    }

}
