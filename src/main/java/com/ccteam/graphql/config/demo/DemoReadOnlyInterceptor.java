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

import com.ccteam.graphql.config.security.JWTTokenUtils;
import com.ccteam.graphql.entities.Member;
import graphql.ExecutionResult;
import graphql.GraphqlErrorBuilder;
import graphql.language.Document;
import graphql.language.Field;
import graphql.language.OperationDefinition;
import graphql.parser.Parser;
import jakarta.annotation.Nonnull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.graphql.support.DefaultExecutionGraphQlResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Refuse every GraphQL mutation of the demo, before anything is executed.
 * <p>
 * A mutation is refused when this instance is the demo instance ({@link DemoProperties#isEnabled()}), whoever the
 * caller is, or when the caller's token carries the {@code ROLE_DEMO} role, whatever the instance. The response looks
 * like the one of a failed data fetcher: {@code null} for each requested field, and an error carrying the
 * {@code demo_read_only} error code, so the client shows its "not available in the demo" message.
 * <p>
 * The role is read from the {@code Authorization} header rather than from the security context, so the check does not
 * depend on which thread the interceptor runs on. The {@link com.ccteam.graphql.config.security.JWTAuthorizationFilter}
 * has already rejected missing, invalid and expired tokens at that point.
 *
 * @author yann39
 * @since 1.4.0
 */
@Slf4j
@Component
public class DemoReadOnlyInterceptor implements WebGraphQlInterceptor {

    public static final String ERROR_CODE = "demo_read_only";

    private final DemoProperties demoProperties;
    private final JWTTokenUtils jwtTokenUtils;

    public DemoReadOnlyInterceptor(DemoProperties demoProperties, JWTTokenUtils jwtTokenUtils) {
        this.demoProperties = demoProperties;
        this.jwtTokenUtils = jwtTokenUtils;
    }

    @Override
    @Nonnull
    public Mono<WebGraphQlResponse> intercept(@Nonnull WebGraphQlRequest request, @Nonnull Chain chain) {
        final List<OperationDefinition> mutations = findMutations(request.getDocument());
        if (mutations.isEmpty() || !(demoProperties.isEnabled() || isDemoCaller(request.getHeaders()))) {
            return chain.next(request);
        }

        // null for every requested field, as graphql-java does when a data fetcher fails
        final Map<String, Object> data = new LinkedHashMap<>();
        mutations.forEach(mutation -> mutation.getSelectionSet().getSelectionsOfType(Field.class)
                .forEach(field -> data.put(field.getResultKey(), null)));

        log.info("Mutation refused in the demo: {}", data.keySet());

        final ExecutionResult result = ExecutionResult.newExecutionResult()
                .data(data)
                .addError(GraphqlErrorBuilder.newError()
                        .message("Not available in the demo")
                        .errorType(ErrorType.FORBIDDEN)
                        .extensions(Map.of("errorCode", ERROR_CODE))
                        .build())
                .build();

        return Mono.just(new WebGraphQlResponse(
                new DefaultExecutionGraphQlResponse(request.toExecutionInput(), result)));
    }

    /**
     * Get the mutation operations of the given GraphQL document. A document that cannot be parsed is left to the
     * GraphQL engine, which rejects it without executing anything.
     */
    private List<OperationDefinition> findMutations(String document) {
        try {
            final Document parsed = Parser.parse(document);
            return parsed.getDefinitionsOfType(OperationDefinition.class).stream()
                    .filter(operation -> operation.getOperation() == OperationDefinition.Operation.MUTATION)
                    .toList();
        } catch (Exception _) {
            return List.of();
        }
    }

    /**
     * Whether the request is authenticated with a token of the demo account.
     */
    private boolean isDemoCaller(HttpHeaders headers) {
        final String authorization = headers.getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return false;
        }
        try {
            return jwtTokenUtils.decodeToken(authorization).getRole() == Member.Role.ROLE_DEMO;
        } catch (Exception _) {
            return false;
        }
    }

}
